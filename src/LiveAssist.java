package garden.leaflens;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// Access state only on the UI thread. Never retain the preview bitmap in a network task.
final class LiveAssist {
    interface Scanner { String[] scan(Bitmap image)throws Exception; }
    private static final int LIMIT=3;
    private static final long HOLD=1400, COOLDOWN=20000;
    private static final class Attempt {
        final int[] thumbnail;
        String[] answer;
        String status="Checking with Gemini…";
        Attempt(int[] pixels){thumbnail=pixels;}
    }
    private final ArrayList<Attempt> history=new ArrayList<>();
    private final ExecutorService pool=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Scanner scanner;
    private Future<?> pending;
    private int[] anchor;
    private long since,next;
    private boolean enabled,closed,blocked;
    private String message;
    LiveAssist(Scanner scanner){this.scanner=scanner;}
    boolean enabled(){return enabled;}
    int attempts(){return history.size();}
    String status(){return message;}
    void enable(boolean value){
        enabled=value&&!closed;
        anchor=null;
        message=null;
        if(!enabled&&pending!=null){
            pending.cancel(true);
            pending=null;
            history.get(history.size()-1).status="Stopped · Tap for options";
        }
    }
    private static int[] thumbnail(Bitmap frame){
        Bitmap small=Bitmap.createScaledBitmap(frame,12,12,true);
        int[] pixels=new int[144];
        small.getPixels(pixels,0,12,0,0,12,12);
        if(small!=frame)small.recycle();
        return pixels;
    }
    private static boolean similar(int[] a,int[] b,int tolerance){
        if(a==null)return false;
        int sum=0;
        for(int i=0;i<a.length;i++)for(int s=0;s<=16;s+=8)
            sum+=Math.abs(((a[i]>>s)&255)-((b[i]>>s)&255));
        return sum<a.length*3*tolerance;
    }
    String[] update(Bitmap frame,LiveDetector.Hit hit,long now){
        message=null;
        if(!enabled||frame==null||hit==null||hit.details!=null||!hit.finished){
            anchor=null;
            return null;
        }
        int[] view=thumbnail(frame);
        for(Attempt attempt:history){
            if(similar(attempt.thumbnail,view,22)){
                anchor=null;
                message=attempt.status;
                return attempt.answer;
            }
        }
        if(blocked||history.size()>=LIMIT){
            message=blocked?"Gemini unavailable · Tap for options":"Scan limit · Tap for options";
            return null;
        }
        if(!similar(anchor,view,16)){anchor=view;since=now;}
        if(pending!=null){message="Waiting for Gemini…";return null;}
        if(now<next){message="Gemini in "+((next-now+999)/1000)+" seconds";return null;}
        if(now-since<HOLD){message="Hold steady for Gemini";return null;}
        Bitmap copy=frame.copy(Bitmap.Config.ARGB_8888,false);
        Attempt attempt=new Attempt(view);
        history.add(attempt);
        message=attempt.status;
        next=now+COOLDOWN;
        anchor=null;
        pending=pool.submit(()->{
            try{
                String[] result=scanner.scan(copy);
                ui.post(()->finish(attempt,result,null,false));
            }catch(IllegalArgumentException unclear){
                ui.post(()->finish(attempt,null,"Unsure · Tap for options",false));
            }catch(Exception error){
                ui.post(()->finish(attempt,null,"Gemini unavailable · Tap for options",true));
            }finally{copy.recycle();}
        });
        return null;
    }
    private void finish(Attempt attempt,String[] answer,String status,boolean stop){
        if(closed||!enabled||pending==null||history.get(history.size()-1)!=attempt)return;
        pending=null;
        attempt.answer=answer;
        attempt.status=status;
        blocked=stop;
    }
    void close(){
        closed=true;
        enable(false);
        history.clear();
        pool.shutdownNow();
    }
}
