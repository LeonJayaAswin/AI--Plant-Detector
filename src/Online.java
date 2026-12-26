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
        c.setRequestProperty("User-Agent","LeafLens/1.4 (Android plant identification)");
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

    static JSONObject predict(Bitmap photo)throws Exception{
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
        JSONObject file=new JSONObject().put("path",path).put("meta",new JSONObject().put("_type","gradio.FileData"));
        JSONObject body=new JSONObject().put("data",new JSONArray().put(file).put("Species"));
        String id=new JSONObject(request(CALL,"application/json",body.toString().getBytes(StandardCharsets.UTF_8))).getString("event_id");
        if(!id.matches("[A-Za-z0-9_-]{1,100}"))throw new IOException();
        return new JSONArray(request(CALL+"/"+id,null,null)).getJSONObject(0);
    }

    static String[] interpret(AssetManager assets,JSONObject output)throws Exception{
        JSONArray ranks=output.getJSONArray("confidences");
        JSONObject best=ranks.getJSONObject(0);
        String label=best.getString("label");
        double score=best.getDouble("confidence");
        double second=ranks.length()>1?ranks.getJSONObject(1).getDouble("confidence"):0;
        if(!label.startsWith("Plantae ")||score<0.15||score<2*second)throw new IllegalArgumentException();
        String[] words=label.split(" \\(",2)[0].split(" +");
        if(words.length<7||!words[5].matches("[A-Z][a-z-]+")||!words[6].matches("[a-z-]+"))
            throw new IllegalArgumentException();
        String name=words[5]+" "+words[6];
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(assets.open("profiles.tsv"),"UTF-8"))){
            String row;
            while((row=reader.readLine())!=null)if(row.startsWith(name+"\t"))return AI.describe(row);
        }
        String family=words[4];
        if(!family.matches("[A-Za-z-]+"))throw new IllegalArgumentException();
        String common=label.contains(" (")&&label.endsWith(")")?label.substring(label.indexOf(" (")+2,label.length()-1):"";
        return new String[]{name,common,
            "Possible match in the "+family+" family. Compare leaves and flowers with a reference image.",
            family+" குடும்பத்தைச் சேர்ந்த தாவரமாக இருக்கலாம். இலைகளையும் பூக்களையும் ஒப்பிடுங்கள்.",
            family+" కుటుంబానికి చెందిన మొక్క కావచ్చు. ఆకులు, పూలను పోల్చండి.",
            "यह "+family+" कुल का पौधा हो सकता है। पत्तियों और फूलों की तुलना करें।"};
    }
}
