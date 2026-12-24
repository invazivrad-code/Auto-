package az.aibridge.mictest;
import okhttp3.*;
import org.json.*;
import android.util.Base64;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class VoiceClient {
 interface Callback {void done(String text);void error(String msg);}
 static final OkHttpClient HTTP=new OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS).pingInterval(20,TimeUnit.SECONDS).build();
 volatile WebSocket ws; volatile boolean cancelled; final AtomicBoolean ended=new AtomicBoolean();
 final ByteArrayOutputStream audio=new ByteArrayOutputStream(); final StringBuilder text=new StringBuilder();
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 void cancel(){cancelled=true;ended.set(true);timer.shutdownNow();if(ws!=null)ws.cancel();}
 void ask(String token,File input,File output,Callback cb){
 new Thread(()->{try{byte[] wav=Files.readAllBytes(input.toPath());if(wav.length<3244)throw new IOException("Səs yazısı çox qısadır");byte[] pcm=resample(wav);if(cancelled)return;
 Request req=new Request.Builder().url("wss://api.openai.com/v1/realtime?model=gpt-realtime-2.1-mini").header("Authorization","Bearer "+token).build();
 ws=HTTP.newWebSocket(req,new WebSocketListener(){
 @Override public void onMessage(WebSocket w,String raw){if(ended.get())return;try{JSONObject e=new JSONObject(raw);String type=e.optString("type");switch(type){
 case "session.created":
 JSONObject format=new JSONObject().put("type","audio/pcm").put("rate",24000);
 JSONObject session=new JSONObject().put("type","realtime").put("output_modalities",new JSONArray().put("audio")).put("instructions","Speak clearly and briefly in Azerbaijani unless asked for another language. Ask for clarification if the speech is unclear.").put("max_output_tokens",700).put("audio",new JSONObject().put("input",new JSONObject().put("format",format).put("turn_detection",JSONObject.NULL)).put("output",new JSONObject().put("format",format).put("voice","marin")));
 emit(w,new JSONObject().put("type","session.update").put("session",session));break;
 case "session.updated":
 for(int i=0;i<pcm.length;i+=24000){int n=Math.min(24000,pcm.length-i);emit(w,new JSONObject().put("type","input_audio_buffer.append").put("audio",Base64.encodeToString(pcm,i,n,Base64.NO_WRAP)));}
 emit(w,new JSONObject().put("type","input_audio_buffer.commit"));emit(w,new JSONObject().put("type","response.create"));break;
 case "response.output_audio.delta":case "response.audio.delta":
 byte[] chunk=Base64.decode(e.getString("delta"),Base64.DEFAULT);if(audio.size()+chunk.length>12_000_000)throw new IOException("Cavab həddən artıq uzundur");audio.write(chunk);break;
 case "response.output_audio_transcript.delta":case "response.audio_transcript.delta":text.append(e.optString("delta"));break;
 case "response.done":
 JSONObject response=e.optJSONObject("response");if(response==null||!"completed".equals(response.optString("status")))throw new IOException("AI cavabı tamamlanmadı");if(audio.size()==0)throw new IOException("Səsli cavab gəlmədi");writeWav(output,audio.toByteArray());if(ended.compareAndSet(false,true)){timer.shutdownNow();w.close(1000,"done");if(!cancelled)cb.done(text.toString());}break;
 case "error":JSONObject err=e.optJSONObject("error");fail(cb,err==null?"API error":"API: "+err.optString("code","error"));break;
 }}catch(Exception ex){fail(cb,"Səs sessiyası xətası: "+ex.getClass().getSimpleName());}}
 @Override public void onFailure(WebSocket w,Throwable t,Response r){fail(cb,r==null?"Şəbəkə bağlantısı alınmadı":"HTTP "+r.code());}
 @Override public void onClosed(WebSocket w,int code,String reason){if(!ended.get())fail(cb,"Bağlantı bağlandı: "+code);}
 });
 if(cancelled){ws.cancel();return;}timer.schedule(()->fail(cb,"Cavab üçün vaxt limiti bitdi"),80,TimeUnit.SECONDS);
 }catch(Exception ex){fail(cb,"Bağlantı hazırlana bilmədi: "+ex.getClass().getSimpleName());}}).start();}
 void fail(Callback cb,String msg){if(ended.compareAndSet(false,true)){timer.shutdownNow();if(ws!=null)ws.cancel();if(!cancelled)cb.error(msg);}}
 static void emit(WebSocket w,JSONObject obj)throws IOException{if(!w.send(obj.toString()))throw new IOException("WebSocket closed");}
 static byte[] resample(byte[] wav){int count=(wav.length-44)/2;ByteBuffer src=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);src.position(44);short[] samples=new short[count];for(int i=0;i<count;i++)samples[i]=src.getShort();int n=count*3/2;ByteBuffer out=ByteBuffer.allocate(n*2).order(ByteOrder.LITTLE_ENDIAN);for(int j=0;j<n;j++){double x=j*2.0/3;int i=(int)x;double a=x-i;out.putShort((short)Math.round(samples[Math.min(i,count-1)]*(1-a)+samples[Math.min(i+1,count-1)]*a));}return out.array();}
 static void writeWav(File f,byte[] pcm)throws IOException{ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);h.put(new byte[]{'R','I','F','F'}).putInt(36+pcm.length).put(new byte[]{'W','A','V','E','f','m','t',' '}).putInt(16).putShort((short)1).putShort((short)1).putInt(24000).putInt(48000).putShort((short)2).putShort((short)16).put(new byte[]{'d','a','t','a'}).putInt(pcm.length);try(FileOutputStream stream=new FileOutputStream(f)){stream.write(h.array());stream.write(pcm);}}
}
