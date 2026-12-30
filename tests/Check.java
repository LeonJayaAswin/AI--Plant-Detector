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
