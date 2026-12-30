package garden.leaflens;

import android.content.res.*;
import android.graphics.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;
import org.tensorflow.lite.Interpreter;

// Owned by a single camera worker for the lifetime of one scan session.
final class LiveDetector implements AutoCloseable {
    private final Interpreter boxes,plants;
    private final AssetManager assets;
    private final byte[][] scores;
    private final int[] pixels=new int[320*320];
    private final ByteBuffer input=ByteBuffer.allocateDirect(320*320*3).order(ByteOrder.nativeOrder());
    private final Map<Integer,Object> outputs=new HashMap<>();
    private final float[][][] bounds;
    private final float[][] labels,confidence;
    private final float[] count=new float[1];
    private int last=-1, repeats=0;
    private int[] anchor;
    private boolean checked;
    private String[] profile;
    private RectF previous;

    static final class Hit {
        final RectF region;
        final String[] details;
        final boolean finished;
        Hit(RectF r,String[] d,boolean done){region=r;details=d;finished=done;}
    }
    static Interpreter open(AssetManager assets,String path)throws IOException{
        try(AssetFileDescriptor fd=assets.openFd(path); FileInputStream stream=fd.createInputStream()){
            return new Interpreter(stream.getChannel().map(FileChannel.MapMode.READ_ONLY,
                fd.getStartOffset(),fd.getLength()),new Interpreter.Options().setNumThreads(2));
        }
    }
    LiveDetector(AssetManager a)throws IOException{
        assets=a;
        boxes=open(a,"boxes.tflite");
        try{
            boxes.allocateTensors();
            int n=boxes.getOutputTensor(0).numElements()/4;
            outputs.put(0,bounds=new float[1][n][4]);
            outputs.put(1,labels=new float[1][n]);
            outputs.put(2,confidence=new float[1][n]);
            outputs.put(3,count);
            plants=open(a,"plants.tflite");
            scores=new byte[1][plants.getOutputTensor(0).numElements()];
        }catch(IOException|RuntimeException e){boxes.close();throw e;}
    }
    private ByteBuffer rgb(Bitmap image,int size){
        Bitmap scaled=Bitmap.createScaledBitmap(image,size,size,true);
        scaled.getPixels(pixels,0,size,0,0,size,size);
        if(scaled!=image)scaled.recycle();
        int sum=0;
        for(int j=0;j<size*size;j++)sum+=(pixels[j]>>8)&255;
        float gain=Math.max(1f,Math.min(4f,72f*size*size/Math.max(1,sum)));
        input.clear();
        for(int j=0;j<size*size;j++){
            int p=pixels[j];
            for(int shift=16;shift>=0;shift-=8)input.put((byte)Math.min(255,((p>>shift)&255)*gain));
        }
        input.flip();
        return input.slice().order(ByteOrder.nativeOrder());
    }
    private RectF pot(Bitmap frame){
        boxes.runForMultipleInputsOutputs(new Object[]{rgb(frame,320)},outputs);
        for(int i=0;i<count[0]&&i<bounds[0].length;i++){
            // COCO label 63 is potted plant in this model's embedded labelmap.
            if((int)labels[0][i]!=63||confidence[0][i]<.36f)continue;
            float[] b=bounds[0][i];
            RectF r=new RectF(b[1],b[0],b[3],b[2]);
            if(r.intersect(0,0,1,1)&&r.width()>.08f&&r.height()>.08f)return r;
        }
        return null;
    }
    // Find the largest connected patch of foliage in the 320px detector input.
    private final boolean[] mask=new boolean[40*40];
    private final int[] queue=new int[40*40];
    private RectF foliage(){
        for(int i=0;i<mask.length;i++){
            int green=0;
            for(int y=0;y<8;y++)for(int x=0;x<8;x++){
                int p=pixels[(i/40*8+y)*320+i%40*8+x];
                int r=(p>>16)&255,g=(p>>8)&255,b=p&255;
                if(g>25&&g>r*.95&&g-b>13&&2*g-r-b>24)green++;
            }
            mask[i]=green>=12;
        }
        int largest=20;
        RectF best=null;
        for(int i=0;i<mask.length;i++){
            if(!mask[i])continue;
            int l=40,t=40,r=0,b=0,end=1;
            queue[0]=i;mask[i]=false;
            for(int k=0;k<end;k++){
                int x=queue[k]%40,y=queue[k]/40;
                l=Math.min(l,x);t=Math.min(t,y);r=Math.max(r,x+1);b=Math.max(b,y+1);
                for(int v=Math.max(0,y-1);v<=Math.min(39,y+1);v++)
                    for(int u=Math.max(0,x-1);u<=Math.min(39,x+1);u++){
                        int j=v*40+u;
                        if(mask[j]){mask[j]=false;queue[end++]=j;}
                    }
            }
            if(end>largest){
                largest=end;
                best=new RectF((l-3)/40f,(t-3)/40f,(r+3)/40f,(b+3)/40f);
                best.intersect(0,0,1,1);
            }
        }
        return best;
    }
    static Bitmap crop(Bitmap frame,RectF r){
        int w=frame.getWidth(),h=frame.getHeight();
        int x=(int)(r.left*w),y=(int)(r.top*h);
        return Bitmap.createBitmap(frame,x,y,Math.max(1,(int)(r.right*w)-x),Math.max(1,(int)(r.bottom*h)-y));
    }
    private int classify(Bitmap image){
        plants.run(rgb(image,224),scores);
        int index=-1,top=0,second=0;
        for(int i=0;i<scores[0].length;i++){
            int v=scores[0][i]&255;
            if(v>top){second=top;top=v;index=i;}
            else second=Math.max(second,v);
        }
        return index==scores[0].length-1||top<110||top-second<24?-1:index;
    }
    // Compare small thumbnails with the view that started this track, to prevent
    // a previous plant's result following the camera as it pans across a garden.
    private boolean sameView(Bitmap frame){
        Bitmap small=Bitmap.createScaledBitmap(frame,10,10,true);
        int[] thumb=new int[100];
        small.getPixels(thumb,0,10,0,0,10,10);
        if(small!=frame)small.recycle();
        int distance=0;
        if(anchor!=null){
            for(int i=0;i<100;i++)for(int shift=0;shift<=16;shift+=8)
                distance+=Math.abs(((thumb[i]>>shift)&255)-((anchor[i]>>shift)&255));
            if(distance<300*24)return true;
        }
        anchor=thumb;
        return false;
    }
    private String[] check(Bitmap frame,int best,boolean close)throws Exception{
        if(close){
            try{return House.identify(assets,frame,false);}
            catch(IllegalArgumentException unknown){/* outside the reference set */}
        }
        if(best<0||close){
            try{return AI.identify(assets,frame);}
            catch(IllegalArgumentException unknown){return null;}
        }
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(assets.open("profiles.tsv"),"UTF-8"))){
            for(int j=0;j<best;j++)reader.readLine();
            return AI.describe(reader.readLine());
        }
    }
    Hit scan(Bitmap frame)throws Exception{
        RectF region=pot(frame);
        if(region==null)region=foliage();
        boolean localized=region!=null;
        if(!localized)region=new RectF(.09f,.13f,.91f,.87f);
        Bitmap patch=crop(frame,region);
        int best=classify(patch);
        if(best<0){
            Bitmap center=Online.foliage(frame,.72);
            best=classify(center);
            if(center!=frame)center.recycle();
        }
        if(patch!=frame)patch.recycle();
        if(!sameView(frame)||previous==null||!RectF.intersects(previous,region)){
            repeats=0;checked=false;profile=null;
        }
        previous=region;
        if(!localized&&best<0){checked=false;repeats=0;profile=null;return null;}
        if(!checked){
            if(best!=last)repeats=0;
            last=best;
            if(++repeats>=2){
                boolean close=region.width()*region.height()>.58f;
                // With no pot or foliage boundary the centre crop can be misleading.
                // Require agreement across a wide view and a tighter central detail.
                boolean supported=localized;
                if(!localized&&classify(frame)==best){
                    Bitmap detail=crop(frame,new RectF(.30f,.30f,.70f,.70f));
                    supported=classify(detail)==best;
                    if(detail!=frame)detail.recycle();
                }
                profile=supported?check(frame,best,close):null;
                checked=true;
                // Revalidate the scene on a fresh frame after a slow comparison.
                if(close||best<0)return new Hit(region,null,false);
            }
        }
        return new Hit(region,profile,checked);
    }
    public void close(){boxes.close();plants.close();}
}
