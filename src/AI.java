package garden.leaflens;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.net.Uri;
import org.json.*;
import org.tensorflow.lite.Interpreter;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.util.Locale;

class AI {
    static String[] identify(AssetManager assets,Bitmap photo) throws Exception {
        ByteBuffer model;
        try(InputStream in=assets.open("plants.tflite")){
            model=ByteBuffer.allocateDirect(in.available()).order(ByteOrder.nativeOrder());
            byte[] chunk=new byte[16384];
            int n;
            while((n=in.read(chunk))!=-1)model.put(chunk,0,n);
            model.rewind();
        }
        int best=-1, strongest=0;
        try(Interpreter interpreter=new Interpreter(model,new Interpreter.Options().setNumThreads(2))){
            int count=interpreter.getOutputTensor(0).numElements();
            int[] views=new int[count];
            int[] peaks=new int[count];
            int[] reflected=new int[count];
            byte[][] scores=new byte[1][count];
            int[] pixels=new int[224*224];
            ByteBuffer input=ByteBuffer.allocateDirect(pixels.length*3).order(ByteOrder.nativeOrder());
            // Require agreement across different crops, not just exposures of one crop.
            // Three central crops plus a 3 x 3 grid. Each crop casts at most one vote per label.
            for(int pass=0;pass<12;pass++){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                int percent=pass==0?100:pass==1?60:pass==2?40:55;
                int x=pass<3?1:(pass-3)%3,y=pass<3?1:(pass-3)/3%3;
                int side=Math.max(1,Math.min(photo.getWidth(),photo.getHeight())*percent/100);
                Bitmap crop=Bitmap.createBitmap(photo,(photo.getWidth()-side)*x/2,(photo.getHeight()-side)*y/2,side,side);
                while(side>448){
                    side/=2;
                    crop=Bitmap.createScaledBitmap(crop,side,side,true);
                }
                Bitmap.createScaledBitmap(crop,224,224,true).getPixels(pixels,0,224,0,0,224,224);
                long sum=0;
                for(int rgb:pixels)sum+=((rgb>>16)&255)+((rgb>>8)&255)+(rgb&255);
                double mean=sum/(pixels.length*3.0);
                double gain=mean<55?Math.min(6,95/Math.max(1,mean)):1;
                int[][] hist=new int[3][256];
                for(int rgb:pixels)for(int c=0;c<3;c++)hist[c][(rgb>>(16-8*c))&255]++;
                int[][] corrected=new int[3][256];
                for(int c=0;c<3;c++){
                    int white=255,n=0;
                    while(white>16&&(n+=hist[c][white])<pixels.length/100)white--;
                    for(int v=0;v<256;v++)corrected[c][v]=(int)(255*Math.sqrt(Math.min(1.0,(double)v/white)));
                }
                for(double exposure:new double[]{gain,gain*1.75,0,0.68,-gain,-1.75*gain}){
                    boolean flip=exposure<0;
                    double scale=Math.abs(exposure);
                    input.clear();
                    for(int j=0;j<pixels.length;j++){
                        int rgb=pixels[flip?j+223-2*(j%224):j];
                        if(exposure==0){
                            for(int c=0;c<3;c++)input.put((byte)corrected[c][(rgb>>(16-8*c))&255]);
                            continue;
                        }
                        input.put((byte)Math.min(255,((rgb>>16)&255)*scale));
                        input.put((byte)Math.min(255,((rgb>>8)&255)*scale));
                        input.put((byte)Math.min(255,(rgb&255)*scale));
                    }
                    input.rewind();
                    interpreter.run(input,scores);
                    int index=0,top=0,second=0;
                    for(int i=0;i<count;i++){
                        int value=scores[0][i]&255;
                        if(value>top){second=top;top=value;index=i;}
                        else second=Math.max(second,value);
                    }
                    
                    if(top>=60&&top-second>=10){
                        if(flip){reflected[index]|=1<<pass;continue;}
                        views[index]|=1<<pass;
                        peaks[index]=Math.max(peaks[index],top);
                    }
                }
            }
            // A subject may fill just one corner. Rank by support, not position.
            for(int i=0;i<count;i++){
                int support=Integer.bitCount(views[i]);
                int stable=Integer.bitCount(views[i]&reflected[i]);
                if(support<2 || stable<1 || peaks[i]<110)continue;
                int strength=peaks[i]+12*support+8*stable;
                if(strength>strongest){best=i;strongest=strength;}
            }
            if(best<0||best==count-1)throw new IllegalArgumentException();
            if(Integer.bitCount(views[best])<4 && peaks[best]<180)throw new IllegalArgumentException();
        }
        try(BufferedReader names=new BufferedReader(new InputStreamReader(assets.open("profiles.tsv"),"UTF-8"))){
            for(int i=0;i<best;i++)names.readLine();
            String row=names.readLine();
            if(row==null)throw new IllegalArgumentException();
            return describe(row);
        }
    }
    static String[] describe(String row){
        String[] fields=row.split("\t",-1);
        if(fields.length!=5)throw new IllegalArgumentException();
        String[] detail=extra(fields[0]);
        String[] values={fields[0],detail==null?"":detail[1],"","","",""};
        for(int i=0;i<4;i++)values[i+2]=(detail==null?"":detail[i+2]+"\n\n")+fields[i+1];
        return values;
    }
    static String[] extra(String name){
        switch(name){
            case "Epipremnum aureum":return new String[]{name,"Golden pothos · Money plant",
                "Golden pothos is a climbing vine in the arum family. Young leaves are usually heart-shaped, often with yellow or pale green markings. Look for small aerial roots at the joints. Brown leaves can remain on a living vine. Check the green nodes for new growth.",
                "மணி பிளான்ட் ஒரு ஏறுகொடி. இளம் இலைகள் இதய வடிவில் இருக்கும். மஞ்சள் அல்லது இளம்பச்சைத் திட்டுகள் இருக்கலாம். தண்டின் கணுக்களில் சிறிய வேர்கள் தோன்றும். இலைகள் காய்ந்தாலும் கொடி உயிருடன் இருக்கலாம். பச்சைக் கணுக்களில் தளிர்கள் உள்ளனவா பாருங்கள்.",
                "మనీ ప్లాంట్ పైకి ఎక్కే తీగ. లేత ఆకులు గుండె ఆకారంలో ఉండి పసుపు లేదా లేత ఆకుపచ్చ మచ్చలు కనిపించవచ్చు. కణుపుల వద్ద చిన్న వేర్లు వస్తాయి. ఆకులు ఎండినా తీగ బతికే ఉండవచ్చు. పచ్చని కణుపుల వద్ద కొత్త చిగుళ్లు చూడండి.",
                "मनी प्लांट एक चढ़ने वाली बेल है। नई पत्तियाँ दिल के आकार की होती हैं। उन पर पीले या हल्के हरे धब्बे हो सकते हैं। गाँठों पर छोटी जड़ें निकलती हैं। सूखी पत्तियों के बावजूद बेल जीवित हो सकती है। हरी गाँठों पर नई कोंपलें देखें।"};
            case "Bellis perennis":return new String[]{name,"Common daisy","A low-growing plant with a yellow centre surrounded by white or pink rays. Its leaves form a rosette close to the ground.",
                "டெய்சி தரைக்கு அருகே வளரும். மஞ்சள் நிற மையத்தைச் சுற்றி வெள்ளை அல்லது இளஞ்சிவப்பு இதழ்கள் இருக்கும்.",
                "డైసీ నేలకు దగ్గరగా పెరుగుతుంది. పసుపు మధ్య భాగం చుట్టూ తెలుపు లేదా గులాబీ రంగు రేకులు ఉంటాయి.",
                "डेज़ी ज़मीन के पास उगती है। इसके पीले केंद्र के चारों ओर सफ़ेद या गुलाबी पंखुड़ियाँ होती हैं।"};
            case "Mangifera indica":return new String[]{name,"Mango",Sample.info[2],Sample.info[3],Sample.info[4],Sample.info[5]};
            case "Aloe vera":return new String[]{name,"Aloe","Thick, pointed leaves store water and grow in a rosette. Look for small teeth along the edges.",
                "கற்றாழையின் தடித்த கூர்மையான இலைகள் நீரைச் சேமிக்கின்றன. ஓரங்களில் சிறிய முட்கள் உள்ளன.",
                "కలబంద మందమైన ఆకుల్లో నీరు నిల్వ ఉంటుంది. అంచుల వెంట చిన్న ముళ్లు ఉంటాయి.",
                "घृतकुमारी की मोटी नुकीली पत्तियाँ पानी जमा करती हैं। किनारों पर छोटे काँटे होते हैं।"};
            case "Hibiscus rosa-sinensis":return new String[]{name,"Chinese hibiscus","A shrub with glossy leaves and large flowers. A long column often extends from the flower centre.",
                "செம்பருத்தி பளபளப்பான இலைகளும் பெரிய பூக்களும் கொண்ட புதர்.",
                "మందార మెరిసే ఆకులు, పెద్ద పువ్వులు గల పొద.",
                "गुड़हल चमकदार पत्तियों और बड़े फूलों वाली झाड़ी है।"};
            case "Helianthus annuus":return new String[]{name,"Sunflower","An annual with rough leaves and a flower head made of many small flowers.",
                "சூரியகாந்தியின் பெரிய பூ பல சிறு மலர்களால் ஆனது.",
                "పొద్దుతిరుగుడు పువ్వులో అనేక చిన్న పూలు ఉంటాయి.",
                "सूरजमुखी का बड़ा फूल कई छोटे फूलों से बना होता है।"};
        }
        return null;
    }
    static String chat(String question,String[] plant,int lang){
        String q=question.toLowerCase(Locale.ROOT);
        if(q.matches(".*(water|தண்ணீர்|நீர்|నీ|पानी).*"))return new String[]{
            "Check the soil before watering. If it is already wet, wait and check drainage. Water needs vary by species.",
            "மண் ஈரமாக இருந்தால் நீர் ஊற்ற வேண்டாம். வடிகாலைச் சரிபார்க்கவும்.",
            "నేల తడిగా ఉంటే నీరు పోయకండి. నీరు బయటకు పోతుందో చూడండి.",
            "मिट्टी गीली हो तो अभी पानी न दें। जल निकासी जाँचें।"}[lang];
        if(q.matches(".*(sun|light|வெயில்|ஒளி|ఎండ|వెలుతురు|धूप|रोशनी).*"))return new String[]{
            "Light needs vary by plant. Introduce stronger sunlight gradually and watch for scorched patches.",
            "வெயிலைப் படிப்படியாக அதிகரிக்கவும். இலைகளில் கருகிய பகுதிகள் உள்ளனவா எனப் பாருங்கள்.",
            "క్రమంగా ఎండ పెంచండి. ఆకులు మాడుతున్నాయేమో చూడండి.",
            "धूप धीरे बढ़ाएँ और पत्तियों पर जले हुए धब्बे देखें।"}[lang];
        if(q.matches(".*(yellow|dry|dead|மஞ்சள்|உலர்|పసుపు|ఎండి|पील|सूख).*"))return new String[]{
            "Check soil moisture, roots and leaf undersides for pests. Dry leaves alone do not prove a plant is dead.",
            "மண் ஈரத்தையும் பூச்சிகளையும் பாருங்கள். காய்ந்த இலைகள் மட்டும் செடி இறந்ததற்குச் சான்றல்ல.",
            "నేల తేమ, పురుగులు చూడండి. ఆకులు ఎండినంత మాత్రాన మొక్క చనిపోయిందని కాదు.",
            "मिट्टी की नमी और कीट जाँचें। केवल सूखी पत्तियों से पौधे की मृत्यु तय नहीं होती।"}[lang];
        if(plant!=null)return plant[0]+" — "+plant[2+lang];
        return new String[]{"Ask about water, sunlight or yellow leaves.","நீர், வெயில் அல்லது மஞ்சள் இலைகள் பற்றி கேளுங்கள்.","నీరు, ఎండ లేదా పసుపు ఆకుల గురించి అడగండి.","पानी, धूप या पीली पत्तियों के बारे में पूछें।"}[lang];
    }
    static JSONObject page(String name,String code)throws Exception{
        URL url=new URL("https://"+code+".wikipedia.org/w/api.php?action=query&prop=extracts%7Clanglinks&titles="+Uri.encode(name)+"&redirects=1&exintro=1&explaintext=1&lllimit=500&format=json&formatversion=2");
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setRequestProperty("User-Agent","LeafLens/1.3 (garden.leaflens Android plant identification)");
        c.setConnectTimeout(6000);c.setReadTimeout(8000);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
            StringBuilder data=new StringBuilder();
            String line;
            while((line=r.readLine())!=null)data.append(line);
            return new JSONObject(data.toString()).getJSONObject("query").getJSONArray("pages").getJSONObject(0);
        }finally{c.disconnect();}
    }
    static String[] article(String name,String code)throws Exception{
        JSONObject p=page(name,"en");
        if(!code.equals("en")){
            JSONArray links=p.getJSONArray("langlinks");
            String title=null;
            for(int i=0;i<links.length();i++){
                JSONObject link=links.getJSONObject(i);
                if(code.equals(link.getString("lang")))title=link.getString("title");
            }
            if(title==null)throw new IOException();
            p=page(title,code);
        }
        String intro=p.getString("extract").split("\n")[0];
        if(intro.trim().isEmpty())throw new IOException();
        if(intro.length()>3000)intro=intro.substring(0,3000)+"…";
        return new String[]{p.getString("title"),intro,"https://"+code+".wikipedia.org/?curid="+p.getLong("pageid")};
    }
}

