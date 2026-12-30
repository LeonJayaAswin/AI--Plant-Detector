package garden.leaflens;

import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import androidx.camera.view.*;
import androidx.lifecycle.*;
import java.util.concurrent.*;

final class LiveView implements LifecycleOwner {
    private final Main app;
    private final LifecycleRegistry life=new LifecycleRegistry(this);
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final PreviewView preview;
    private final LifecycleCameraController camera;
    private final FrameLayout stage;
    private final Button name,light;
    private final LiveAssist assist=new LiveAssist(Gemini::scanFrame);
    private final TextView tip;
    private static final String AUTO_GEMINI="auto_gemini";
    private Button auto;
    private String[] online;
    private final View box;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private LiveDetector detector;
    private boolean closed,torch;
    private Bitmap current;
    private LiveDetector.Hit hit;
    private final Runnable next=this::sample;
    public Lifecycle getLifecycle(){return life;}

    LiveView(Main activity){
        app=activity;
        life.setCurrentState(Lifecycle.State.CREATED);
        camera=new LifecycleCameraController(app);
        camera.setEnabledUseCases(0);
        preview=new PreviewView(app);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        stage=new FrameLayout(app);
        stage.setBackgroundColor(Color.BLACK);
        stage.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        box=new View(app);
        box.setVisibility(View.GONE);
        GradientDrawable edge=new GradientDrawable();
        edge.setStroke(app.dp(4),0xffb6ff68);
        edge.setColor(0x0dffffff);
        edge.setCornerRadius(app.dp(12));
        box.setBackground(edge);
        box.setOnClickListener(v->open());
        stage.addView(box);
        name=app.button("Point at one plant",true,this::open);
        name.setMaxLines(2);
        name.setEnabled(false);
        app.box.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        tip=app.text("Tap a name or box for details. Camera stays local.",16,app.ink);
        if(app.gemini){
            auto=app.button("Auto Gemini · Off",false,this::toggleAssist);
            applyAssist(app.prefs.getBoolean(AUTO_GEMINI,false));
        }
        tip.setGravity(Gravity.CENTER);
        LinearLayout controls=new LinearLayout(app);
        app.add(controls,-2,6);
        light=app.button("Light on",false,this::toggleLight);
        light.setEnabled(false);
        Button back=app.button("Back",false,app::home);
        for(Button b:new Button[]{light,back}){
            app.box.removeView(b);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            lp.setMargins(app.dp(4),0,app.dp(4),0);
            controls.addView(b,lp);
        }
        app.box.setPadding(app.dp(8),0,app.dp(8),app.dp(8));
        app.scroll.setFillViewport(true);
        app.box.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
        stage.setKeepScreenOn(true);
    }

    void start(){
        if(closed)return;
        try{
            life.setCurrentState(Lifecycle.State.RESUMED);
            preview.setController(camera);
            camera.bindToLifecycle(this);
            var init=camera.getInitializationFuture();
            init.addListener(()->{
                if(closed)return;
                try{
                    init.get();
                    light.setEnabled(camera.getCameraInfo()!=null&&camera.getCameraInfo().hasFlashUnit());
                    ui.post(next);
                }catch(Exception e){failed();}
            },app.getMainExecutor());
        }catch(RuntimeException e){failed();}
    }
    private void toggleAssist(){
        if(assist.enabled()){setAssist(false);return;}
        new android.app.AlertDialog.Builder(app)
            .setTitle("Use Gemini for unknown plants?")
            .setMessage("Auto Gemini stays on for future live scans until you turn it off. When a plant is unclear, a steady frame and close-up go to Google, which may use them to improve AI. Avoid people and private details. Up to 3 requests per scan session use your free quota.")
            .setNegativeButton("Keep local",null)
            .setPositiveButton("Turn on",(d,w)->setAssist(true)).show();
    }
    private void setAssist(boolean on){
        if(closed)return;
        app.prefs.edit().putBoolean(AUTO_GEMINI,on).apply();
        applyAssist(on);
    }
    private void applyAssist(boolean on){
        assist.enable(on);
        online=null;
        if(auto!=null)auto.setText(on?"Auto Gemini · On":"Auto Gemini · Off");
        tip.setText(on?"Unknown plants may be sent to Google.":"Tap a name or box for details. Camera stays local.");
        if(current!=null)show(current,hit);
    }
    private void toggleLight(){
        torch=!torch;
        camera.enableTorch(torch);
        light.setText(torch?"Light off":"Light on");
    }
    private void failed(){
        if(closed)return;
        app.home();
        app.alert("Live scan could not start. Check camera access or choose a photo from your gallery.");
    }
    private void sample(){
        if(closed)return;
        Bitmap view;
        try{view=preview.getBitmap();}
        catch(IllegalStateException e){failed();return;}
        if(view==null){ui.postDelayed(next,250);return;}
        executor.execute(()->{
            try{
                int w=view.getWidth(),h=view.getHeight();
                float f=Math.min(1,960f/Math.max(w,h));
                Bitmap frame=Bitmap.createScaledBitmap(view,Math.max(1,Math.round(w*f)),Math.max(1,Math.round(h*f)),true);
                if(frame!=view)view.recycle();
                if(detector==null)detector=new LiveDetector(app.getAssets());
                LiveDetector.Hit match=detector.scan(frame);
                ui.post(()->{
                    if(closed)return;
                    if(w==preview.getWidth()&&h==preview.getHeight())show(frame,match);
                    else show(null,null);
                    ui.postDelayed(next,230);
                });
            }catch(Exception|LinkageError e){
                android.util.Log.e("LeafLive","Frame analysis failed",e);
                ui.post(this::failed);
            }
        });
    }
    private void show(Bitmap frame,LiveDetector.Hit match){
        if(current!=null&&current!=frame)current.recycle();
        current=frame;hit=match;
        online=assist.update(frame,match,SystemClock.elapsedRealtime());
        if(assist.enabled())tip.setText(online!=null?"Gemini suggestion · Tap for details":
            "Google may receive unclear views · "+assist.attempts()+"/3 sent");
        name.setEnabled(current!=null);
        if(match==null){
            box.setVisibility(View.GONE);
            name.setText("No match yet · Check this view");
            return;
        }
        RectF r=match.region;
        int w=stage.getWidth(),h=stage.getHeight();
        int min=app.dp(48);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.max(min,(int)(w*r.width())),Math.max(min,(int)(h*r.height())));
        lp.leftMargin=Math.max(0,Math.min(w-lp.width,(int)(w*r.left)));
        lp.topMargin=Math.max(0,Math.min(h-lp.height,(int)(h*r.top)));
        box.setLayoutParams(lp);
        box.setVisibility(View.VISIBLE);
        String[] plant=online!=null?online:match.details;
        String label;
        if(plant!=null)label=plant[1].isEmpty()?plant[0]:plant[1];
        else if(assist.status()!=null)label=assist.status();
        else label=match.finished?"Unsure · Tap for options":"Hold steady…";
        name.setText(label);
        box.setContentDescription(plant==null?"Check this plant":"Open details for "+label);
    }
    private void open(){
        if(current==null||closed)return;
        app.original=app.selection=app.photo=current;
        current=null;
        if(online==null&&(hit==null||hit.details==null)){app.review();return;}
        app.result=online!=null?online:hit.details;
        app.scanSource=online!=null?"Live scan · Gemini":"Live scan · Possible species";
        app.candidate=null;
        app.details();
    }
    void close(){
        closed=true;
        assist.close();
        ui.removeCallbacks(next);
        camera.unbind();
        preview.setController(null);
        life.setCurrentState(Lifecycle.State.DESTROYED);
        executor.execute(()->{if(detector!=null)detector.close();});
        executor.shutdown();
    }
}
