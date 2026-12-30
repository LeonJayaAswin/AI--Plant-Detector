package garden.leaflens;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

public class Main extends Activity {
    final int green=0xff15563e, ink=0xff17382d, muted=0xff496358, pale=0xffe2efdf, paper=0xfffafbf6;
    final String[] labels={"English","தமிழ்","తెలుగు","हिन्दी"};
    final String[] codes={"en","ta","te","hi"};
    SharedPreferences prefs;
    TextToSpeech voice;
    volatile boolean ready;
    boolean bright,gemini;
    int lang,version;
    String page="home",draft="";
    Bitmap original,photo;
    String[] result,candidate;
    Bitmap selection;
    final Map<String,String[]> articles=new HashMap<>();
    ArrayList<String> messages=new ArrayList<>();
    ScrollView scroll;
    LinearLayout box;
    Runnable resume;
    Thread worker;
    String scanSource="";
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    public void onCreate(Bundle state){
        super.onCreate(state);
        gemini=Gemini.ready(this);
        prefs=getSharedPreferences("leaf",0);
        prefs.edit().remove("key").remove("model").apply();
        lang=prefs.getInt("lang",0);
        voice=new TextToSpeech(this,status->ready=status==TextToSpeech.SUCCESS);
        voice.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
            public void onStart(String id){}
            public void onDone(String id){}
            public void onError(String id){
                runOnUiThread(()->{
                    if(!isFinishing()&&!isDestroyed()&&id.equals(version+"-"+lang))
                        alert("Speech failed. Check your voice download and connection, then try again.");
                });
            }
        });
        home();
    }
    protected void onStop(){voice.stop();super.onStop();}
    protected void onDestroy(){if(worker!=null)worker.interrupt();version++;voice.shutdown();super.onDestroy();}
    public void onBackPressed(){
        if(page.equals("home"))super.onBackPressed();
        else if((page.equals("details")&&scanSource.startsWith("Live scan"))||(page.equals("review")&&fromLive))liveScan();
        else if(page.equals("chat"))returnFromChat();
        else if(page.equals("busy"))resume.run();
        else home();
    }
    LiveView live;
    boolean fromLive;
    void endLive(){
        if(live!=null){live.close();live=null;}
    }
    void cameraAccess(boolean stream){
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},stream?41:42);
        }else if(stream)liveScan();
        else pick(true);
    }
    public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request!=41&&request!=42)return;
        if(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)cameraAccess(request==41);
        else alert("Allow camera access in Settings to scan live. You can still choose a gallery photo.");
    }
    void liveScan(){
        fromLive=true;
        screen("live");
        try{live=new LiveView(this);live.start();}
        catch(RuntimeException e){home();alert("Camera unavailable. Try a photo instead.");}
    }
    protected void onPause(){endLive();super.onPause();}
    protected void onResume(){
        super.onResume();
        if(page.equals("live")&&live==null)cameraAccess(true);
    }
    void screen(String id){
        endLive();
        if(worker!=null){worker.interrupt();worker=null;}
        version++;
        page=id;
        voice.stop();
        scroll=new ScrollView(this);
        scroll.setBackgroundColor(paper);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i.consumeSystemWindowInsets();
        });
        box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22),dp(18),dp(22),dp(32));
        scroll.addView(box);
        setContentView(scroll);
    }
    void add(View v,int height,int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height);
        p.topMargin=dp(gap);
        box.addView(v,p);
    }
    TextView text(String s,int size,int color){
        TextView t=new TextView(this);
        t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(size>=23)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(3),1);
        add(t,-2,10);
        return t;
    }
    void title(String s){text(s,30,ink);}
    void note(String s){text(s,18,muted);}
    Button button(String s,boolean primary,Runnable action){
        Button b=new Button(this);
        b.setAllCaps(false);
        b.setText(s);b.setTextSize(19);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(primary?Color.WHITE:green);
        b.setMinHeight(dp(58));b.setPadding(dp(12),dp(12),dp(12),dp(12));
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(primary?green:pale);
        shape.setCornerRadius(dp(16));
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x3399bb99),shape,null));
        b.setStateListAnimator(null);
        b.setOnClickListener(v->action.run());
        add(b,-2,12);
        return b;
    }
    ImageView picture(int height){
        ImageView image=new ImageView(this);
        if(photo==null)image.setImageResource(R.drawable.leaf);
        else {image.setImageBitmap(photo);image.setContentDescription("Your plant photo");}
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        add(image,dp(height),18);
        return image;
    }
    void home(){
        fromLive=false;scanSource="";original=photo=selection=null;result=candidate=null;bright=false;draft="";messages.clear();
        screen("home");
        text("LeafLens",24,green).setGravity(Gravity.CENTER);
        picture(128);
        title("What’s this plant?");
        note("Point your camera at one plant or use a photo.");
        button("Live scan",true,()->cameraAccess(true));
        button("Take a photo",false,()->cameraAccess(false));
        button("Choose from gallery",false,()->pick(false));
        button("Ask about plants",false,this::chat);
        button("Try an example",false,()->{result=Sample.info;details();});
        note("Free plant scans and online descriptions. No account needed.");
    }
    void alert(String s){new AlertDialog.Builder(this).setMessage(s).setPositiveButton("OK",null).show();}
    EditText field(String hint,String value){
        EditText e=new EditText(this);
        e.setHint(hint);e.setText(value);e.setTextSize(19);e.setTextColor(ink);
        e.setMinHeight(dp(56));
        add(e,-2,10);
        return e;
    }
    void pick(boolean camera){
        Intent i=new Intent(camera?MediaStore.ACTION_IMAGE_CAPTURE:Intent.ACTION_GET_CONTENT);
        if(camera){
            Photo.file(this).delete();
            i.putExtra(MediaStore.EXTRA_OUTPUT,Photo.URI);
            i.setClipData(ClipData.newRawUri("Plant",Photo.URI));
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else i.setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,camera?1:2);}
        catch(ActivityNotFoundException e){alert("No compatible app found. Try another photo source.");}
    }
    protected void onActivityResult(int request,int status,Intent data){
        super.onActivityResult(request,status,data);
        if(status!=RESULT_OK){Photo.file(this).delete();return;}
        try{
            Uri uri=request==1?Photo.URI:data.getData();
            original=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                double scale=Math.min(1,1600.0/Math.max(w,h));
                decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            photo=selection=original;
            bright=false;
            review();
        }catch(Exception e){alert("Could not open this photo. Try another one.");}
        finally{Photo.file(this).delete();}
    }
    void review(){
        screen("review");
        title("Check your photo");
        ImageView preview=picture(175);
        preview.setOnTouchListener((v,event)->{
            if(event.getAction()==MotionEvent.ACTION_UP){
                Matrix inverse=new Matrix();
                if(!preview.getImageMatrix().invert(inverse))return true;
                float[] point={event.getX(),event.getY()};
                inverse.mapPoints(point);
                int w=selection.getWidth(),h=selection.getHeight();
                int side=Math.min(w,h)/2;
                if(side<100||point[0]<0||point[1]<0||point[0]>=w||point[1]>=h)return true;
                int x=Math.min(w-side,Math.max(0,(int)point[0]-side/2));
                int y=Math.min(h-side,Math.max(0,(int)point[1]-side/2));
                selection=photo=Bitmap.createBitmap(selection,x,y,side,side);
                bright=false;
                review();
            }
            return true;
        });
        if(selection!=original)button("Restore full photo",false,()->{
            photo=selection=original;
            bright=false;
            review();
        });
        if(gemini){
            note("Gemini sends this photo and a close-up to Google. Google may use them to improve AI. Avoid private photos.");
            button("Identify with Gemini",true,()->ask(null,true));
        }
        note("BioCLIP sends your photo to Hugging Face. Avoid private photos.");
        button(gemini?"Try BioCLIP instead":"Identify online",!gemini,()->ask(null,true,false,false));
        button("Compare indoor vines",false,()->ask(null,false,true));
        button("Scan on this phone",false,()->ask(null,false));
        note("Compare indoor vines checks nine common climbing plants on your phone.");
        note("Tap the plant in the photo to zoom in. At night, use a lamp. For dry plants, include the stem and seeds.");
        button(bright?"Use original photo":"Brighten dark photo",false,()->{
            bright=!bright;
            photo=selection;
            if(bright){
                photo=Bitmap.createBitmap(selection.getWidth(),selection.getHeight(),Bitmap.Config.ARGB_8888);
                Paint p=new Paint();
                p.setColorFilter(new ColorMatrixColorFilter(new float[]{1.65f,0,0,0,12,0,1.65f,0,0,12,0,0,1.65f,0,12,0,0,0,1,0}));
                new Canvas(photo).drawBitmap(selection,0,0,p);
            }
            review();
        });
        if(fromLive)button("Continue live scan",false,this::liveScan);
        button("Choose another photo",false,this::home);
        note("Results look up the plant name on Wikipedia. The phone scan keeps your photo on this device.");
    }
    void ask(String question,boolean online){ask(question,online,false);}
    void ask(String question,boolean online,boolean house){ask(question,online,house,online&&gemini);}
    void ask(String question,boolean online,boolean house,boolean google){
        boolean scan=question==null;
        resume=scan?this::review:this::chat;
        screen("busy");
        int ticket=version;
        title(scan?"Looking at your plant…":"Thinking…");
        if(google)note(scan?"Gemini is checking the photo and close-up…":"Asking Gemini…");
        else if(online)note("Checking BioCLIP 2 and comparing leaf details…");
        if(house)note("Comparing the plant and close views of its leaves with vine photos…");
        add(new ProgressBar(this),dp(60),24);
        button("Cancel",false,resume);
        Bitmap image=photo;
        String[] current=result;
        int language=lang;
        worker=new Thread(()->{
            try{
                Online.Result prediction=!scan||!online?null:google?Gemini.identify(getAssets(),image):Online.identify(getAssets(),image);
                String[] values=!scan?null:house?House.identify(getAssets(),image,true):online?prediction.values:AI.identify(getAssets(),image);
                String used=!scan?"":house?"Possible species · Indoor vine":online?prediction.source:"On-device scan";
                String reply=scan?null:google?Gemini.chat(question,current,language):AI.chat(question,current,language);
                runOnUiThread(()->{
                    if(ticket!=version)return;
                    if(scan){scanSource=used;candidate=prediction==null?null:prediction.candidate;result=values;details();}
                    else{messages.add("You: "+question);messages.add("LeafLens: "+reply);draft="";chat();}
                });
            }catch(Exception | LinkageError e){
                runOnUiThread(()->{
                    if(ticket!=version)return;
                    resume.run();
                    if(google&&!(scan&&e instanceof IllegalArgumentException)){
                        Throwable cause=e.getCause()==null?e:e.getCause();
                        String reason=String.valueOf(cause.getMessage()).toLowerCase(Locale.ROOT);
                        String issue=reason.contains("permission denied")||reason.contains("app check")?
                            "Firebase denied access to Gemini on this device.":
                            reason.contains("quota")||reason.contains("resource_exhausted")?
                            "Gemini has reached its free usage limit.":"Gemini could not complete the request.";
                        alert(issue+(scan?" Try BioCLIP or scan on this phone.":" Try the offline guide."));
                    }else if(e instanceof IllegalArgumentException && !house){
                        new AlertDialog.Builder(this).setTitle("Is this a climbing houseplant?")
                            .setMessage("The scan could not confirm a species. I can compare the leaves with nine common vines on this phone.")
                            .setPositiveButton("Compare vines",(d,w)->ask(null,false,true))
                            .setNegativeButton("Try another view",null).show();
                    }else if(e instanceof IllegalArgumentException){
                        alert("No clear match among the nine vines. Try a close photo of one leaf and the stem.");
                    }else alert(online?"Online scan unavailable. Try again or use the phone scan.":"Unable to scan on this device. Please try again.");
                });
            }
        });
        worker.start();
    }
    void language(Runnable redraw){
        button("Language · "+labels[lang],false,()->new AlertDialog.Builder(this)
            .setTitle("Choose a language").setSingleChoiceItems(labels,lang,(d,i)->{
                lang=i;prefs.edit().putInt("lang",i).apply();d.dismiss();redraw.run();
            }).show());
    }
    void speak(String words){
        if(!ready){alert("Speech is not ready. Try again or check Android text-to-speech settings.");return;}
        Locale requested=Locale.forLanguageTag(codes[lang]+"-IN");
        android.speech.tts.Voice selected=voice.setLanguage(requested)<0?null:voice.getVoice();
        if(selected==null||
            !requested.getLanguage().equals(selected.getLocale().getLanguage())||
            (selected.getFeatures()!=null&&selected.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))||
            voice.speak(words,TextToSpeech.QUEUE_FLUSH,null,version+"-"+lang)==TextToSpeech.ERROR)
            new AlertDialog.Builder(this).setMessage("Install a voice for "+labels[lang]+" in Android text-to-speech settings, then try again.")
                .setNegativeButton("Close",null).setPositiveButton("Voice settings",(d,w)->{
                    try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
                    catch(ActivityNotFoundException e){startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                }).show();
    }
    void details(){
        screen("details");
        note(result==Sample.info?"Example · illustration":scanSource+" · May be incorrect");
        title(result[0]);
        if(!result[1].isEmpty())note(result[1]);
        picture(photo==null?100:190);
        if(candidate!=null)button("Compare with "+candidate[0],false,()->{
            new AlertDialog.Builder(this).setTitle("Possible match · "+candidate[0])
                .setMessage(candidate[2+lang]).setPositiveButton("Close",null)
                .setNeutralButton("Listen",(d,w)->speak(candidate[2+lang])).show();
        });
        if(scanSource.startsWith("Possible species"))button("Zoom in and retry",false,this::review);
        if(fromLive&&result!=Sample.info){
            button("Continue live scan",false,this::liveScan);
            button("Check this view online",false,this::review);
        }
        language(this::details);

        button("Listen",true,()->speak(result[2+lang]));
        button("Stop reading",false,()->voice.stop());
        text(result[2+lang],20,ink);
        if(result!=Sample.info){
            if(result[2].contains(" belongs to the "))note("Plant records · LeafLens with data adapted from Royal Botanic Gardens, Kew · WCVP · CC BY 3.0");
            lookup();
        }
        button("Ask about this plant",false,this::chat);
        button("Back to home",false,this::home);
    }
    void lookup(){
        String name=result[0];
        int ticket=version,language=lang;
        String key=name+"-"+language;
        TextView status=text("Loading more details from Wikipedia…",18,muted);
        TextView body=text("",19,ink);
        Button read=button("Listen to article",false,()->speak(body.getText().toString()));
        Button source=button("Open Wikipedia",false,()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(articles.get(key)[2])));}
            catch(ActivityNotFoundException e){alert(articles.get(key)[2]);}
        });
        read.setVisibility(View.GONE);
        source.setVisibility(View.GONE);
        Runnable show=()->{
            String[] article=articles.get(key);
            status.setText(article[0]+" · Wikipedia contributors · CC BY-SA 4.0");
            body.setText(article[1]);
            read.setVisibility(View.VISIBLE);
            source.setVisibility(View.VISIBLE);
        };
        if(articles.containsKey(key)){show.run();return;}
        new Thread(()->{
            try{
                String[] article=AI.article(name,codes[language]);
                runOnUiThread(()->{
                    articles.put(key,article);
                    if(version==ticket)show.run();
                });
            }catch(Exception e){
                runOnUiThread(()->{if(version==ticket)status.setText("Online article unavailable in this language. Your plant profile is above.");});
            }
        }).start();
    }
    void returnFromChat(){if(result==null)home();else details();}
    void chat(){
        screen("chat");
        title("Plant chat");
        button(result==null?"Back to home":"Back to "+result[0],false,this::returnFromChat);
        if(result!=null)note("Discussing "+result[0]);
        language(this::chat);
        if(gemini)note("Ask Gemini shares your question and the plant name with Google. Avoid private details.");
        note("Offline guide · Ask about water, sunlight, yellow leaves or the scanned plant.");
        for(int i=0;i<messages.size();i++)text(messages.get(i),19,i%2==0?green:ink);
        EditText input=field("Type your question",draft);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1200)});
        if(gemini)button("Ask Gemini",true,()->{
            draft=input.getText().toString().trim();
            if(draft.isEmpty())input.setError("Enter a question");
            else ask(draft,true);
        });
        button(gemini?"Ask offline guide":"Send",!gemini,()->{
            draft=input.getText().toString().trim();
            if(draft.isEmpty())input.setError("Enter a question");
            else ask(draft,false);
        });
        if(!messages.isEmpty())scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
}
