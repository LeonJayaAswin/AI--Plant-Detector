package garden.leaflens;

import ai.onnxruntime.*;
import android.content.res.*;
import android.graphics.Bitmap;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;

// DINOv2 Small: one normalized global vector plus the mean of the patch vectors.
final class House {
    private static final int D=384;
    private static final float[] MEAN={.485f,.456f,.406f}, STD={.229f,.224f,.225f};

    static float[] embed(OrtEnvironment env,OrtSession session,Bitmap bitmap)throws Exception{
        int size=224;
        int[] pixels=new int[size*size];
        while(bitmap.getWidth()>448&&bitmap.getHeight()>448)
            bitmap=Bitmap.createScaledBitmap(bitmap,bitmap.getWidth()/2,bitmap.getHeight()/2,true);
        Bitmap.createScaledBitmap(bitmap,size,size,true).getPixels(pixels,0,size,0,0,size,size);
        FloatBuffer input=ByteBuffer.allocateDirect(pixels.length*12).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for(int c=0;c<3;c++)
            for(int pixel:pixels)input.put((((pixel>>(16-8*c))&255)/255f-MEAN[c])/STD[c]);
        input.rewind();
        try(OnnxTensor t=OnnxTensor.createTensor(env,input,new long[]{1,3,size,size});
            OrtSession.Result out=session.run(Collections.singletonMap("pixel_values",t))){
            float[][] tokens=((float[][][])out.get(0).getValue())[0];
            float[] vector=new float[2*D];
            System.arraycopy(tokens[0],0,vector,0,D);
            for(int k=1;k<tokens.length;k++)
                for(int j=0;j<D;j++)vector[D+j]+=tokens[k][j];
            for(int start:new int[]{0,D}){
                double sum=1e-12;
                for(int j=start;j<start+D;j++)sum+=vector[j]*vector[j];
                float weight=(float)((start==0?.6:.4)/Math.sqrt(sum));
                for(int j=start;j<start+D;j++)vector[j]*=weight;
            }
            return vector;
        }
    }

    // Score each species against three independent reference observations.
    // User-selected climbing foliage plants. This excludes upright herbs with similar leaves.
    private static final Set<String> VINES=new HashSet<>(Arrays.asList(
        "Epipremnum aureum","Epipremnum pinnatum","Monstera deliciosa","Hedera helix",
        "Philodendron hederaceum","Piper betle","Scindapsus pictus","Syngonium podophyllum","Ipomoea batatas"));
    static String[] identify(AssetManager assets,Bitmap image,boolean vinesOnly)throws Exception{
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(AssetFileDescriptor file=assets.openFd("house.onnx");
            FileInputStream stream=new FileInputStream(file.getFileDescriptor());
            OrtSession.SessionOptions options=new OrtSession.SessionOptions();
            DataInputStream index=new DataInputStream(new BufferedInputStream(assets.open("references.bin")))){
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            ByteBuffer model=stream.getChannel().map(FileChannel.MapMode.READ_ONLY,file.getStartOffset(),file.getLength());
            int count=index.readInt();
            String[] names=new String[count];
            double[][] scores=new double[count][4];
            try(OrtSession session=env.createSession(model,options)){
                float[][] features=new float[4][];
                for(int k=0;k<4;k++){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    features[k]=embed(env,session,k==0?image:Online.foliage(image,new double[]{1,.44,.30,.21}[k]));
                }
                for(int i=0;i<count;i++){
                    names[i]=index.readUTF();
                    int samples=index.readInt();
                    double[][] similarity=new double[4][samples];
                    for(int r=0;r<samples;r++){
                        for(int j=0;j<2*D;j++){
                            float value=index.readFloat();
                            for(int k=0;k<4;k++)similarity[k][r]+=value*features[k][j];
                        }
                    }
                    for(int k=0;k<4;k++){
                        Arrays.sort(similarity[k]);
                        for(int j=samples-3;j<samples;j++)scores[i][k]+=similarity[k][j]/3;
                    }
                }
            }
            double best=0,next=0;
            int winner=-1;
            for(int i=0;i<count;i++){
                if(vinesOnly&&!VINES.contains(names[i]))continue;
                double[] row=scores[i];
                Arrays.sort(row);
                double score=.6*row[3]+.4*row[2];
                if(score>best){next=best;winner=i;best=score;}
                else if(score>next)next=score;
            }
            if(winner<0||best<(vinesOnly?.40:.50)||best-next<(vinesOnly?.008:.035))throw new IllegalArgumentException();
            return profile(assets,names[winner]);
        }
    }

    static String[] profile(AssetManager assets,String name)throws Exception{
        if(name.equals("Epipremnum aureum"))return AI.extra(name);
        for(String path:new String[]{"profiles.tsv","reference-profiles.tsv"}){
            try(BufferedReader r=new BufferedReader(new InputStreamReader(assets.open(path),"UTF-8"))){
                String line;
                while((line=r.readLine())!=null)if(line.startsWith(name+"\t")){
                    if(path.equals("profiles.tsv"))return AI.describe(line);
                    return line.split("\t");
                }
            }
        }
        throw new IllegalArgumentException();
    }
}
