package garden.leaflens;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.*;

final class Online {
    private static final String ROOT="https://imageomics-bioclip-2-demo.hf.space/gradio_api/";
    private static final String CALL="call/lambda";

    private static String request(String route,String type,byte[] payload)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        HttpURLConnection c=(HttpURLConnection)new URL(ROOT+route).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(40000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent","LeafLens/1.6 (Android plant identification)");
        try{
            if(payload!=null){
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(payload.length);
                c.setRequestProperty("Content-Type",type);
                try(OutputStream out=c.getOutputStream()){out.write(payload);}
            }
            int code=c.getResponseCode();
            if(code!=200)throw new IOException("BioCLIP HTTP "+code);
            try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
                String line;
                boolean complete=false;
                long end=android.os.SystemClock.elapsedRealtime()+60000;
                while((line=r.readLine())!=null){
                    if(Thread.currentThread().isInterrupted()||android.os.SystemClock.elapsedRealtime()>end)
                        throw new InterruptedIOException();
                    if(payload!=null)return line;
                    if(line.startsWith("event:"))complete=line.substring(6).trim().equals("complete");
                    if(complete&&line.startsWith("data:"))return line.substring(5).trim();
                }
                throw new IOException("No prediction");
            }
        }finally{c.disconnect();}
    }

    private static JSONObject upload(Bitmap photo)throws Exception{
        // Re-encode pixels only. Do not forward the original filename, GPS or EXIF fields.
        double factor=Math.min(1,960.0/Math.max(photo.getWidth(),photo.getHeight()));
        Bitmap scaled=Bitmap.createScaledBitmap(photo,Math.max(1,(int)Math.round(photo.getWidth()*factor)),
                Math.max(1,(int)Math.round(photo.getHeight()*factor)),true);
        String boundary="Leaf"+UUID.randomUUID();
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        data.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"files\"; filename=\"plant.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        if(!scaled.compress(Bitmap.CompressFormat.JPEG,92,data))throw new IOException();
        data.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        String path=new JSONArray(request("upload","multipart/form-data; boundary="+boundary,data.toByteArray())).getString(0);
        return new JSONObject().put("path",path).put("meta",new JSONObject().put("_type","gradio.FileData"));
    }

    private static JSONObject classify(JSONObject file,String method,String task)throws Exception{
        JSONObject body=new JSONObject().put("data",new JSONArray().put(file).put(task));
        String id=new JSONObject(request(method,"application/json",body.toString().getBytes(StandardCharsets.UTF_8))).getString("event_id");
        if(!id.matches("[A-Za-z0-9_-]{1,100}"))throw new IOException();
        JSONObject response=new JSONArray(request(method+"/"+id,null,null)).getJSONObject(0);
        return response;
    }

    static final class Result {
        final String[] values;
        final String source;
        final String[] candidate;
        Result(String[] values,String source){this(values,source,null);}
        Result(String[] values,String source,String[] candidate){
            this.values=values;
            this.source=source;
            this.candidate=candidate;
        }
    }

    static final class Match {
        final String genus,species,family,common;
        final double score,runner;
        final java.util.Map<String,Double> candidates=new java.util.HashMap<>();
        Match(JSONObject output)throws JSONException{
            JSONArray ranks=output.getJSONArray("confidences");
            JSONObject best=ranks.getJSONObject(0);
            String label=best.getString("label");
            String[] words=label.split(" \\(",2)[0].split(" +");
            if(!label.startsWith("Plantae ")||words.length<7||!words[4].matches("[A-Za-z-]+")
                    ||!words[5].matches("[A-Z][a-z-]+")||!words[6].matches("[a-z-]+"))
                throw new IllegalArgumentException();
            family=words[4];
            genus=words[5];
            species=genus+" "+words[6];
            common=label.contains(" (")&&label.endsWith(")")?label.substring(label.indexOf(" (")+2,label.length()-1):"";
            score=best.getDouble("confidence");
            runner=ranks.length()>1?ranks.getJSONObject(1).getDouble("confidence"):0;
            for(int i=0;i<Math.min(5,ranks.length());i++){
                JSONObject row=ranks.getJSONObject(i);
                String[] fields=row.getString("label").split(" \\(",2)[0].split(" +");
                if(fields.length>=7&&"Plantae".equals(fields[0]))
                    candidates.put(fields[5]+" "+fields[6],row.getDouble("confidence"));
            }
        }
        boolean supports(String name){
            Double weight=candidates.get(name);
            return weight!=null && weight>=score*.45;
        }
        boolean strong(){return score>=0.50 && score>=2*runner;}
    }

    // Locate surviving green foliage on a coarse grid. In dry scenes with no
    // green evidence, keep the centre. Use a broad crop when foliage is widespread.
    static Bitmap detail(Bitmap image){
        Bitmap center=foliage(image,0);
        int side=center.getWidth();
        return illuminate(center,side);
    }
    static Bitmap foliage(Bitmap image,double fraction){
        int w=image.getWidth(),h=image.getHeight();
        int grid=64;
        Bitmap thumb=Bitmap.createScaledBitmap(image,grid,grid,true);
        int[] pixels=new int[grid*grid];
        thumb.getPixels(pixels,0,grid,0,0,grid,grid);
        double total=0,sx=0,sy=0;
        int green=0;
        for(int k=0;k<pixels.length;k++){
            int rgb=pixels[k],r=(rgb>>16)&255,g=(rgb>>8)&255,b=rgb&255;
            if(g<30||g<r*0.93||g-b<16||2*g-r-b<30)continue;
            double weight=Math.min(100,2*g-r-b);
            sx+=weight*(k%grid+.5);
            sy+=weight*(k/grid+.5);
            total+=weight;
            green++;
        }
        boolean focus=green>=16&&green<grid*grid/3;
        int side=Math.max(1,(int)(Math.min(w,h)*(fraction>0?fraction:focus?0.59:0.72)));
        int cx=focus?(int)(sx*w/(total*grid)):w/2;
        int cy=focus?(int)(sy*h/(total*grid)):h/2;
        Bitmap center=Bitmap.createBitmap(image,Math.max(0,Math.min(w-side,cx-side/2)),
            Math.max(0,Math.min(h-side,cy-side/2)),side,side);
        return center;
    }
    private static Bitmap illuminate(Bitmap center,int side){
        int size=Math.min(720,side);
        Bitmap small=Bitmap.createScaledBitmap(center,size,size,true);
        int[] colors=new int[size*size];
        small.getPixels(colors,0,size,0,0,size,size);
        long sum=0;
        for(int p:colors)sum+=((p>>16)&255)+((p>>8)&255)+(p&255);
        double mean=sum/(3.0*colors.length);
        double gamma=Math.max(0.35,Math.min(1,Math.log(0.43)/Math.log(Math.min(0.99,(mean+1)/255))));
        int[] table=new int[256];
        for(int i=0;i<256;i++)table[i]=(int)Math.round(255*Math.pow(i/255.0,gamma));
        for(int i=0;i<colors.length;i++){
            int p=colors[i];
            colors[i]=0xff000000|(table[(p>>16)&255]<<16)|(table[(p>>8)&255]<<8)|table[p&255];
        }
        return Bitmap.createBitmap(colors,size,size,Bitmap.Config.ARGB_8888);
    }

    // Keep weak species leads explicitly tentative. A shared family alone
    // cannot resolve a species, even if both model calls name the same family.
    static Result identify(AssetManager assets,Bitmap image)throws Exception{
        Match first=null;

        try{first=new Match(classify(upload(image),CALL,"Species"));}
        catch(IllegalArgumentException notPlant){ /* Inspect the foliage view before giving up. */ }
        catch(Exception offline){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            try{return new Result(AI.identify(assets,image),"Online unavailable · Phone estimate");}
            catch(IllegalArgumentException unknown){throw new IOException("Service unavailable",offline);}
        }
        String[] local=null;
        try{local=AI.identify(assets,image);}
        catch(IllegalArgumentException | LinkageError ignored){}
        if(first!=null){
            if(local!=null&&local[0].equals(first.species))return new Result(local,"Both models agree");
            if(local!=null && first.supports(local[0]) && local[0].startsWith(first.genus+" ") && !first.strong())
                return new Result(local,"Possible species · Close alternatives",species(assets,first).values);
            if(first.strong()&&(local==null||!local[0].startsWith(first.genus+" ")))return species(assets,first);
        }
        Match close=null;
        try{close=new Match(classify(upload(detail(image)),CALL,"Species"));}
        catch(Exception ignored){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();}
        if(close!=null&&local!=null&&local[0].equals(close.species))
            return new Result(local,"Phone and close view agree");
        String[] reference=null;
        try{reference=House.identify(assets,image,false);}
        catch(Exception|LinkageError ignored){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();}
        if(reference!=null && ((first!=null&&first.supports(reference[0])) ||
                (close!=null&&close.supports(reference[0]))))
            return new Result(reference,"BioCLIP and leaf comparison agree");
        if(first==null){
            if(close!=null&&close.strong())return species(assets,close);
            throw new IllegalArgumentException("No reliable plant match");
        }
        if(reference!=null && first.score<0.12 && (close==null||close.score<0.12))
            return new Result(reference,"Possible species · Leaf comparison");
        if(close!=null && first.species.equals(close.species) && Math.max(first.score,close.score)>=0.40 &&
                Math.min(first.score,close.score)>=0.12){
            Result r=species(assets,first);
            if(local!=null&&local[0].startsWith(first.genus+" "))
                return new Result(r.values,"Possible species · Check both matches",local);
            return new Result(r.values,"Possible species · Two views agree");
        }
        if(close!=null && close.strong() && (first.family.equals(close.family)||first.score<0.1))
            return species(assets,close);
        if(local!=null && (local[0].startsWith(first.genus+" ") ||
                (close!=null&&local[0].startsWith(close.genus+" ")))){
            Match alternate=local[0].startsWith(first.genus+" ")?first:close;
            return new Result(local,"Possible species · Verify leaf details",species(assets,alternate).values);
        }
        if(first.strong())return species(assets,first);
        if(close!=null&&!first.species.equals(close.species)&&first.genus.equals(close.genus)&&Math.max(first.score,close.score)>=0.30){
            Match lead=first.score>=close.score?first:close;
            Match alt=lead==first?close:first;
            return new Result(species(assets,lead).values,"Possible species · Check both matches",
                    lead.species.equals(alt.species)?null:species(assets,alt).values);
        }
        throw new IllegalArgumentException("Need a clearer species photo");
    }

    static Result species(AssetManager assets,Match match)throws IOException{
        if(match.species.equals("Epipremnum aureum"))return new Result(AI.extra(match.species),"BioCLIP 2 · Online");
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(assets.open("reference-profiles.tsv"),"UTF-8"))){
            String row;
            while((row=reader.readLine())!=null)
                if(row.startsWith(match.species+"\t"))return new Result(row.split("\t"),"BioCLIP 2 · Online");
        }
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(assets.open("profiles.tsv"),"UTF-8"))){
            String row;
            while((row=reader.readLine())!=null)
                if(row.startsWith(match.species+"\t"))return new Result(AI.describe(row),"BioCLIP 2 · Online");
        }
        String f=match.family;
        return new Result(new String[]{match.species,match.common,
            "Possible match in the "+f+" family. Compare leaves and flowers with a reference image.",
            f+" குடும்பத்தைச் சேர்ந்த தாவரமாக இருக்கலாம். இலைகளையும் பூக்களையும் ஒப்பிடுங்கள்.",
            f+" కుటుంబానికి చెందిన మొక్క కావచ్చు. ఆకులు, పూలను పోల్చండి.",
            "यह "+f+" कुल का पौधा हो सकता है। पत्तियों और फूलों की तुलना करें।"},"BioCLIP 2 · Online");
    }

}
