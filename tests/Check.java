package garden.leaflens;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.speech.tts.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;

public class Check extends Instrumentation {
    String mode,only;
    public void onCreate(Bundle b){mode=b.getString("mode","all");only=b.getString("only","");start();}
    void log(String s){android.util.Log.i("LeafCheck",s);}
    public void onStart(){
        Bundle result=new Bundle();
        try{
            if(mode.startsWith("pref-")||mode.equals("weather")){
                livePreference();
                result.putString("status","completed");
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(mode.equals("assist")||mode.equals("assist-local")){
                assist(mode.equals("assist"));
                result.putString("status","completed");
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(mode.equals("live")){
                live();
                result.putString("status","completed");
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(mode.equals("prepare")){
                String example="{\"decision\":\"possible\",\"species\":\"Mangifera indica\",\"common\":\"Mango\",\"en\":\"Mango\",\"ta\":\"மா\",\"te\":\"మామిడి\",\"hi\":\"आम\"}";
                if(!Gemini.parse(example)[0].equals("Mangifera indica"))throw new AssertionError();
                try{Gemini.parse("{\"decision\":\"retry\"}");throw new AssertionError();}catch(IllegalArgumentException expected){}
                try{Gemini.parse(example.replace("Mangifera indica","Anacardiaceae"));throw new AssertionError();}catch(IllegalArgumentException expected){}
                try{Gemini.parse(example.replace("மா","Mango"));throw new AssertionError();}catch(IOException expected){}
                log("Fixture parsing passed including retry, family and script checks");
            }
            if(mode.equals("speech")||mode.equals("all"))speech();
            if(!mode.equals("speech")){
                for(String file:getContext().getAssets().list("")){ if(!file.endsWith(".jpg")||(!only.isEmpty()&&!file.matches(only)))continue;
                    try(InputStream in=getContext().getAssets().open(file)){
                        Bitmap photo=BitmapFactory.decodeStream(in);
                        if(mode.equals("gemini")||mode.equals("prepare")){
                            if(photo==null)throw new AssertionError(file);
                            if(mode.equals("prepare")){
                                if(Gemini.preview(photo)==null)throw new AssertionError(file);
                                log(file+" = Gemini request prepared locally");
                                if(file.equals("private.jpg"))log("Indoor vine = "+House.identify(getTargetContext().getAssets(),photo,true)[0]);
                                else log(file+" phone = "+AI.identify(getTargetContext().getAssets(),photo)[0]);
                            }else{
                                if(!Gemini.ready(getTargetContext()))throw new AssertionError("Firebase configuration missing");
                                try{
                                    Online.Result r=Gemini.identify(getTargetContext().getAssets(),photo);
                                    log(file+" = "+r.values[0]+" | "+r.source);
                                }catch(IllegalArgumentException retry){log(file+" = retry");}
                                catch(Exception failure){
                                    Throwable reason=failure.getCause()==null?failure:failure.getCause();
                                    String msg=String.valueOf(reason.getMessage()).replaceAll("AIza[\\w-]+|[A-Za-z0-9_-]{30,}|[0-9]{8,}","[redacted]");
                                    log(file+" = "+reason.getClass().getSimpleName()+" "+msg.substring(0,Math.min(450,msg.length())));
                                }
                                Thread.sleep(5000);
                            }
                            continue;
                        }
                        if(file.equals("private.jpg"))continue;
                        if(file.startsWith("vine-")){
                            if(mode.equals("vines")||mode.equals("online")){
                                String[] vine=House.identify(getTargetContext().getAssets(),photo,true);
                                log(file+" = "+vine[0]+" | Vine comparison");
                            }
                            continue;
                        }
                        if(mode.equals("vines"))continue;
                        if(mode.equals("online")){
                            Thread.sleep(1800);
                            try{
                                Online.Result match=Online.identify(getTargetContext().getAssets(),photo);
                                log(file+" = "+match.values[0]+" | "+match.source+(match.candidate==null?"":" | compare "+match.candidate[0]));
                            }catch(IllegalArgumentException e){log(file+" = retry");}
                            catch(Exception ex){log(file+" = network error "+ex);}
                            continue;
                        }
                        String[] values=AI.identify(getTargetContext().getAssets(),photo);
                        log(file+" = "+values[0]);
                    }catch(IllegalArgumentException e){log(file+" = retry");}
                }
            }
            if(!mode.equals("prepare")&&!mode.equals("gemini"))for(String code:new String[]{"en","ta","te","hi"}){
                try{log("Online "+code+" "+AI.article("Mangifera indica",code)[0]);}catch(Exception e){log("Network "+code+" "+e);}
                Thread.sleep(1200);
            } result.putString("status","completed");
        }catch(Throwable t){log(android.util.Log.getStackTraceString(t));result.putString("failure",t.toString());}
        finish(Activity.RESULT_OK,result);
    }
    // Unbound previews keep the emulator's test pattern out of network calls.
    void livePreference()throws Exception{
        Main app=(Main)startActivitySync(new Intent(getTargetContext(),Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        var fld=Main.class.getDeclaredField("live");
        Class<?> type=fld.getType();
        var ctor=type.getDeclaredConstructor(Main.class);
        var render=type.getDeclaredMethod("show",Bitmap.class,LiveDetector.Hit.class);
        var button=type.getDeclaredField("auto");
        var label=type.getDeclaredField("name");
        var ai=type.getDeclaredField("assist");
        var box=type.getDeclaredField("box");
        var enable=type.getDeclaredMethod("setAssist",boolean.class);
        for(var item:new java.lang.reflect.AccessibleObject[]{ctor,render,button,label,ai,box,enable})item.setAccessible(true);
        Runnable open=()->{
            try{
                app.screen("live");app.fromLive=true;
                fld.set(app,ctor.newInstance(app));
            }catch(Exception e){throw new RuntimeException(e);}
        };
        runOnMainSync(open);
        Object view=fld.get(app);
        LiveAssist helper=(LiveAssist)ai.get(view);
        boolean expected=mode.equals("pref-restart")||mode.equals("weather");
        log(mode+" restored "+helper.enabled()+" pid "+android.os.Process.myPid());
        if(helper.enabled()!=expected)throw new AssertionError("Incorrect saved setting");
        if(mode.equals("pref-enable")){
            runOnMainSync(()->{
                try{enable.invoke(view,true);}catch(Exception e){throw new RuntimeException(e);}
            });
            runOnMainSync(open);
            if(!((LiveAssist)ai.get(fld.get(app))).enabled())throw new AssertionError("Reopen failed");
            log("Reopened live scan with Auto Gemini on");
        }else if(mode.equals("pref-restart")){
            runOnMainSync(()->{
                try{((android.widget.Button)button.get(view)).performClick();}catch(Exception e){throw new RuntimeException(e);}
            });
            if(helper.enabled())throw new AssertionError("Disable failed");
            log("Turned off via Auto Gemini button");
        }else if(mode.equals("weather")){
            try(LiveDetector detector=new LiveDetector(getTargetContext().getAssets())){
                for(String file:getContext().getAssets().list("")){
                    if(!file.matches("(dead[012]|dandelionnight[02]|nightHibiscus0)[.]jpg"))continue;
                    Bitmap image;
                    try(InputStream stream=getContext().getAssets().open(file)){image=BitmapFactory.decodeStream(stream);}
                    String[] status={""};
                    int before=helper.attempts();
                    for(int i=0;i<320;i++){
                        LiveDetector.Hit hit=detector.scan(image);
                        runOnMainSync(()->{
                            try{
                                render.invoke(view,image,hit);
                                status[0]=((android.widget.Button)label.get(view)).getText().toString();
                            }catch(Exception e){throw new RuntimeException(e);}
                        });
                        if(i>=2&&(hit==null||hit.details!=null||status[0].contains("Tap for options")||
                                (helper.attempts()>before&&helper.status()==null)))break;
                        Thread.sleep(240);
                    }
                    log(file+" = "+status[0]+" | Gemini requests "+(helper.attempts()-before));
                }
            }
        }
        runOnMainSync(app::home);
        Thread.sleep(350);
    }

    void assist(boolean network)throws Exception{
        Main app=(Main)startActivitySync(new Intent(getTargetContext(),Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Bitmap source;
        try(InputStream in=getContext().getAssets().open("private.jpg")){
            source=BitmapFactory.decodeStream(in);
        }
        Bitmap plant=Bitmap.createScaledBitmap(source,540,960,true);
        LiveDetector.Hit match=null;
        try(LiveDetector detector=new LiveDetector(getTargetContext().getAssets())){
            for(int i=0;i<4;i++)match=detector.scan(plant);
        }
        log("Local preview "+(match==null?"no box":match.region+" "+(match.details==null?"unresolved":match.details[0])));
        LiveDetector.Hit unclear=new LiveDetector.Hit(new RectF(0,0,1,1),null,true);
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        LiveAssist mock=new LiveAssist(frame->{calls.incrementAndGet();return Sample.info;});
        Bitmap changed=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        changed.eraseColor(Color.BLUE);
        runOnMainSync(()->{
            mock.update(plant,unclear,0);
            mock.update(plant,unclear,2500);
            if(mock.attempts()!=0)throw new AssertionError("disabled");
            mock.enable(true);
            mock.update(plant,null,3000);
            mock.update(plant,new LiveDetector.Hit(unclear.region,Sample.info,true),5100);
            mock.update(plant,unclear,5200);
            mock.update(plant,unclear,6000);
            if(mock.attempts()!=0)throw new AssertionError("premature upload");
            mock.update(plant,unclear,6800);
        });
        Thread.sleep(300);
        runOnMainSync(()->{
            if(mock.update(changed,unclear,7100)!=null)throw new AssertionError("stale answer");
            mock.update(changed,unclear,9400);
            if(mock.update(plant,unclear,30000)!=Sample.info||calls.get()!=1)throw new AssertionError("repeat");
            mock.close();
        });
        log("Local checks passed: opt-in, known plant, stillness, changed view, cooldown, reuse");
        LiveAssist cap=new LiveAssist(frame->Sample.info);
        runOnMainSync(()->cap.enable(true));
        for(int i=0;i<4;i++){
            Bitmap scene=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
            scene.eraseColor(new int[]{Color.BLACK,Color.BLUE,Color.WHITE,Color.RED}[i]);
            long stamp=i*25000L;
            runOnMainSync(()->{
                cap.update(scene,unclear,stamp);
                cap.update(scene,unclear,stamp+1600);
            });
            Thread.sleep(150);
        }
        if(cap.attempts()!=3)throw new AssertionError("session limit");
        runOnMainSync(cap::close);
        log("Fourth distinct auto request blocked");
        if(!network)return;
        if(match==null||match.details!=null||!match.finished)throw new AssertionError("Expected unresolved plant");
        final LiveDetector.Hit hit=match;
        // Drive the actual live view with the approved frame only, without binding a camera.
        java.lang.reflect.Field fld=Main.class.getDeclaredField("live");
        Class<?> type=fld.getType();
        var ctor=type.getDeclaredConstructor(Main.class);
        var enable=type.getDeclaredMethod("setAssist",boolean.class);
        var render=type.getDeclaredMethod("show",Bitmap.class,LiveDetector.Hit.class);
        var box=type.getDeclaredField("box");
        var label=type.getDeclaredField("name");
        var ai=type.getDeclaredField("assist");
        for(var field:new java.lang.reflect.AccessibleObject[]{ctor,enable,render,box,label,ai})field.setAccessible(true);
        runOnMainSync(()->{
            try{
                app.screen("live");app.fromLive=true;
                Object view=ctor.newInstance(app);
                fld.set(app,view);
                var stageField=type.getDeclaredField("stage");
                stageField.setAccessible(true);
                var stage=(android.widget.FrameLayout)stageField.get(view);
                android.widget.ImageView replay=new android.widget.ImageView(app);
                replay.setImageBitmap(plant);
                replay.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
                stage.addView(replay,1,new android.widget.FrameLayout.LayoutParams(-1,-1));
                stage.post(()->{
                    int width=stage.getHeight()*plant.getWidth()/plant.getHeight();
                    android.widget.LinearLayout.LayoutParams params=(android.widget.LinearLayout.LayoutParams)stage.getLayoutParams();
                    params.width=Math.min(stage.getWidth(),width);
                    params.gravity=android.view.Gravity.CENTER_HORIZONTAL;
                    stage.setLayoutParams(params);
                });
                enable.invoke(view,true);
            }catch(Exception e){throw new RuntimeException(e);}
        });
        Object view=fld.get(app);
        LiveAssist helper=(LiveAssist)ai.get(view);
        String[] status={""};
        int[] attempts={0};
        for(int i=0;i<240;i++){
            runOnMainSync(()->{
                try{
                    render.invoke(view,plant,hit);
                    status[0]=((android.widget.Button)label.get(view)).getText().toString();
                    attempts[0]=helper.attempts();
                    if(helper.attempts()>0&&helper.status()==null)status[0]="READY "+status[0];
                }catch(Exception e){throw new RuntimeException(e);}
            });
            if(status[0].startsWith("READY ")){
                Thread.sleep(450);
                Bitmap screen=getUiAutomation().takeScreenshot();
                try(OutputStream stream=new FileOutputStream(new File(app.getCacheDir(),"live-replay.png"))){
                    screen.compress(Bitmap.CompressFormat.PNG,100,stream);
                }
                runOnMainSync(()->{
                    try{((android.view.View)box.get(view)).performClick();}
                    catch(Exception e){throw new RuntimeException(e);}
                });
                break;
            }
            if(!app.page.equals("live")||status[0].contains("unavailable")||status[0].contains("Unsure"))break;
            Thread.sleep(300);
        }
        log("Gemini requests "+attempts[0]+"; displayed "+status[0]);
        if(!"details".equals(app.page)||!"Live scan · Gemini".equals(app.scanSource))throw new AssertionError("No Gemini details");
        log("Tapped box opened "+app.result[0]+" / "+app.result[1]);
        if(!"Epipremnum aureum".equals(app.result[0]))throw new AssertionError("Unexpected species");
        runOnMainSync(app::home);
    }
    void live()throws Exception{
        Main app=(Main)startActivitySync(new Intent(getTargetContext(),Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->app.cameraAccess(true));
        Thread.sleep(4200);
        if(!"live".equals(app.page))throw new AssertionError("Camera failed to start");
        java.lang.reflect.Field view=Main.class.getDeclaredField("live");
        Object live=view.get(app);
        java.lang.reflect.Field current=live.getClass().getDeclaredField("current");
        current.setAccessible(true);
        runOnMainSync(()->{
            try{
                Bitmap frame=(Bitmap)current.get(live);
                log("Camera frame "+(frame==null?"unavailable":frame.getWidth()+"x"+frame.getHeight()));
            }catch(Exception e){throw new RuntimeException(e);}
        });
        Bitmap example=null;
        LiveDetector.Hit chosen=null;
        try(LiveDetector detector=new LiveDetector(getTargetContext().getAssets())){
            for(String file:getContext().getAssets().list("")){
                if(!file.endsWith(".jpg"))continue;
                try(InputStream in=getContext().getAssets().open(file)){
                    Bitmap frame=BitmapFactory.decodeStream(in);
                    long start=SystemClock.elapsedRealtime();
                    detector.scan(frame);
                    detector.scan(frame);
                    LiveDetector.Hit hit=detector.scan(frame);
                    log(file+" "+(hit==null?"no box":hit.region+" "+(hit.details==null?"unknown":hit.details[0]))+
                        " ms/frame "+(SystemClock.elapsedRealtime()-start)/3);
                    if(hit!=null&&hit.details!=null){example=frame;chosen=hit;}
                }
            }
            Bitmap blank=Bitmap.createBitmap(320,480,Bitmap.Config.ARGB_8888);
            blank.eraseColor(Color.GRAY);
            detector.scan(blank);
            if(detector.scan(blank)!=null)throw new AssertionError("False match on blank frame");
            log("Blank frame cleared");
        }
        if(example==null)throw new AssertionError("No names");
        final Bitmap image=example;
        final LiveDetector.Hit named=chosen;
        java.lang.reflect.Method show=live.getClass().getDeclaredMethod("show",Bitmap.class,LiveDetector.Hit.class);
        show.setAccessible(true);
        java.lang.reflect.Field box=live.getClass().getDeclaredField("box");
        box.setAccessible(true);
        runOnMainSync(()->{
            try{
                show.invoke(live,image,named);
                ((android.view.View)box.get(live)).performClick();
            }catch(Exception e){throw new RuntimeException(e);}
        });
        if(!"details".equals(app.page)||!named.details[0].equals(app.result[0]))throw new AssertionError("Tap failed");
        log("Box tap opened "+app.result[0]+" details");
        runOnMainSync(app::onBackPressed);
        Thread.sleep(2200);
        log("Back returned to "+app.page);
        runOnMainSync(app::home);
    }
    void speech()throws Exception{
        Main app=(Main)startActivitySync(new Intent(getTargetContext(),Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<100&&!app.ready;i++)Thread.sleep(100);
        log("ready "+app.ready+" engine "+app.voice.getDefaultEngine());
        if(!app.ready)throw new AssertionError("Speech not ready");
        app.voice.setSpeechRate(1.65f);
        BlockingQueue<String> events=new LinkedBlockingQueue<>();
        app.voice.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){log("started "+id);}
            public void onDone(String id){events.add("done "+id);}
            public void onError(String id){events.add("failed "+id);}
        });
        String[] profile;
        try(InputStream in=getContext().getAssets().open("Mangifera indica.jpg")){
            profile=AI.identify(getTargetContext().getAssets(),BitmapFactory.decodeStream(in));
        }
        for(int i=0;i<4;i++){
            final int index=i;
            String code=app.codes[i];
            runOnMainSync(()->{app.lang=index;app.result=profile;app.details();app.speak(profile[2+index]);});
            log(code+" voice "+app.voice.getVoice());
            log(code+" playback "+events.poll(70,TimeUnit.SECONDS));
            File out=new File(app.getCacheDir(),code+".wav");
            app.voice.synthesizeToFile(profile[2+i],new Bundle(),out,code);
            log(code+" synthesis "+events.poll(20,TimeUnit.SECONDS)+" bytes "+out.length());
            try(RandomAccessFile f=new RandomAccessFile(out,"r")){
                f.seek(44);int peak=0;
                while(f.getFilePointer()+2<=Math.min(65536,f.length()))peak=Math.max(peak,Math.abs((int)Short.reverseBytes(f.readShort())));
                log(code+" peak "+peak);
            }
            out.delete();
        }
    }
}
