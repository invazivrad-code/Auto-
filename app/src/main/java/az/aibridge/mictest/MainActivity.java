package az.aibridge.mictest;
import android.Manifest;
import android.app.Activity;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.graphics.Color;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.nio.*;
import java.util.*;

public class MainActivity extends Activity {
 AudioManager audio; Spinner spinner; TextView report,status; Button test,refresh,play,stop; ProgressBar meter;
 ArrayList<AudioDeviceInfo> devices=new ArrayList<>(); volatile boolean cancel; boolean running; File file; MediaPlayer player;
 static final int RATE=16000, N=RATE*6;
 @Override public void onCreate(Bundle b){super.onCreate(b);audio=(AudioManager)getSystemService(AUDIO_SERVICE);file=new File(getCacheDir(),"test.wav");file.delete();
 ScrollView sc=new ScrollView(this); LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(24,48,24,32);l.setBackgroundColor(0xff0c1729);sc.addView(l);setContentView(sc);
 sc.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(a.left,a.top,a.right,a.bottom);return i;});
 label(l,"AI BRIDGE",30); label(l,"V0.1 — Mikrofon diaqnostikası",18); label(l,"Avtomobil dayanmış vəziyyətdə test edin. Səs yalnız telefonda saxlanılır.",15);
 refresh=button(l,"Cihazları yenilə",()->{if(permissions()) scan();}); spinner=new Spinner(this);spinner.setBackgroundColor(0xffeeeeee);l.addView(spinner);
 test=button(l,"6 saniyəlik mikrofon testi",()->start()); stop=button(l,"Dayandır",()->{cancel=true;stopPlayer();}); play=button(l,"Yazını dinlə",()->listen());meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(100);l.addView(meter);
 status=label(l,"Gözlənilir",18);report=label(l,"",14);report.setTextIsSelectable(true);
 button(l,"Nəticəni kopyala",()->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("AI Bridge",report.getText())));
 button(l,"Yazını sil",()->{if(!running){stopPlayer();file.delete();play.setEnabled(false);}});
 test.setEnabled(false);play.setEnabled(false);stop.setEnabled(false);if(permissions())scan();}
 TextView label(LinearLayout l,String t,int s){TextView v=new TextView(this);v.setText(t);v.setTextColor(Color.WHITE);v.setTextSize(s);v.setPadding(0,12,0,12);l.addView(v);return v;}
 Button button(LinearLayout l,String t,Runnable r){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setOnClickListener(v->r.run());l.addView(b);return b;}
 boolean permissions(){ArrayList<String> p=new ArrayList<>();for(String a:new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.BLUETOOTH_CONNECT})if(checkSelfPermission(a)!=PackageManager.PERMISSION_GRANTED)p.add(a);if(p.isEmpty())return true;requestPermissions(p.toArray(new String[0]),11);return false;}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==11&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==0&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==0)scan();}
 boolean bt(AudioDeviceInfo d){return d!=null&&(d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||d.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET);}
 String desc(AudioDeviceInfo d){if(d==null)return "Naməlum";return d.getProductName()+" / "+(bt(d)?"Bluetooth HFP/SCO":d.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC?"Telefon mikrofonu":"Audio type "+d.getType())+" / ID "+d.getId();}
 void scan(){if(running)return;devices.clear();devices.add(null);ArrayList<String> names=new ArrayList<>();names.add("Avtomatik");StringBuilder log=new StringBuilder("Android API: "+Build.VERSION.SDK_INT+"\nCommunication cihazları:\n");int selected=0;
 try{for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices()){devices.add(d);names.add(desc(d));log.append(desc(d)).append('\n');if(selected==0&&bt(d))selected=devices.size()-1;}log.append("\nGirişlər:\n");for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS))log.append(desc(d)).append('\n');ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(a);spinner.setSelection(selected);report.setText(log);status.setText(selected==0?"Bluetooth danışıq çıxışı görünmür":"Bluetooth aşkarlanıb");test.setEnabled(true);}catch(Exception e){status.setText(e.toString());}}
 void start(){if(running||!permissions()||devices.isEmpty())return;stopPlayer();file.delete();cancel=false;running=true;test.setEnabled(false);refresh.setEnabled(false);spinner.setEnabled(false);play.setEnabled(false);stop.setEnabled(true);AudioDeviceInfo d=devices.get(spinner.getSelectedItemPosition());status.setText("Marşrut hazırlanır");new Thread(()->capture(d)).start();}
 void capture(AudioDeviceInfo d){AudioRecord rec=null;int old=audio.getMode();boolean changed=false,routed=false;StringBuilder log=new StringBuilder("Seçilən: "+desc(d)+"\n");Set<String> routes=new LinkedHashSet<>();byte[] pcm=new byte[N*2];int count=0,peak=0;long energy=0;boolean b=false,o=false,u=false,silenced=false;
 try{if(old!=AudioManager.MODE_NORMAL&&old!=AudioManager.MODE_IN_COMMUNICATION)throw new IllegalStateException("Telefon zəngi aktivdir");audio.setMode(AudioManager.MODE_IN_COMMUNICATION);changed=true;
 if(d!=null){routed=audio.setCommunicationDevice(d);log.append("setCommunicationDevice: ").append(routed).append('\n');long end=SystemClock.elapsedRealtime()+3500;while(routed&&!cancel&&SystemClock.elapsedRealtime()<end){AudioDeviceInfo x=audio.getCommunicationDevice();if(x!=null&&x.getId()==d.getId())break;SystemClock.sleep(100);}}
 if(cancel)throw new InterruptedException();log.append("Kommunikasiya çıxışı: ").append(desc(audio.getCommunicationDevice())).append('\n');
 int min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);if(min<=0)throw new IOException("Audio formatı dəstəklənmir");
 rec=new AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION).setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()).setBufferSizeInBytes(Math.max(min*2,6400)).build();
 if(rec.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("AudioRecord initialization");rec.startRecording();if(rec.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Mikrofon başlamadı");runOnUiThread(()->status.setText("Danışın — 6 saniyə"));
 short[] chunk=new short[320];long deadline=SystemClock.elapsedRealtime()+10000;
 while(!cancel&&count<N&&SystemClock.elapsedRealtime()<deadline){int n=rec.read(chunk,0,Math.min(chunk.length,N-count),AudioRecord.READ_NON_BLOCKING);if(n<0)throw new IOException("Audio read "+n);if(n==0){SystemClock.sleep(10);continue;}AudioDeviceInfo x=rec.getRoutedDevice();routes.add(desc(x));if(count>=RATE/2){if(x==null)u=true;else if(bt(x))b=true;else o=true;}AudioRecordingConfiguration c=rec.getActiveRecordingConfiguration();if(c!=null&&c.isClientSilenced())silenced=true;long block=0;for(int j=0;j<n;j++){int v=chunk[j];peak=Math.max(peak,Math.abs(v));long sq=(long)v*v;energy+=sq;block+=sq;pcm[count*2]=(byte)v;pcm[count*2+1]=(byte)(v>>8);count++;}int m=Math.min(100,(int)(Math.sqrt((double)block/n)*100/8192));runOnUiThread(()->meter.setProgress(m));}
 if(!cancel&&count>0)wav(pcm,count*2);log.append("\nFaktiki AudioRecord girişləri:\n");for(String x:routes)log.append(x).append('\n');log.append("Müddət: ").append(count/(double)RATE).append(" s\nPik: ").append(peak).append("\nRMS: ").append(count==0?0:Math.sqrt((double)energy/count)).append("\nSusdurulub: ").append(silenced);
 log.append("\nNƏTİCƏ: ").append(cancel?"DAYANDIRILDI":count<N?"NATAMAM":silenced||peak==0?"SƏS TƏSDİQLƏNMƏDİ":b&&!o&&!u?"BLUETOOTH GİRİŞİ AŞKARLANDI — yazını dinləyin":o&&!b&&!u?"BLUETOOTH GİRİŞİ YOXDUR":"QARIŞIQ/NAMƏLUM MARŞRUT");
 }catch(Exception e){log.append("\nTEST XƏTASI: ").append(e);file.delete();}finally{if(rec!=null){try{rec.stop();}catch(Exception ignored){}rec.release();}if(routed)try{audio.clearCommunicationDevice();}catch(Exception ignored){}if(changed)try{audio.setMode(old);}catch(Exception ignored){}if(cancel)file.delete();String text=log.toString();runOnUiThread(()->{running=false;if(isDestroyed()){file.delete();return;}report.setText(text);status.setText("Test bitdi");meter.setProgress(0);refresh.setEnabled(true);spinner.setEnabled(true);test.setEnabled(true);stop.setEnabled(false);play.setEnabled(file.exists());});}}
 void wav(byte[] pcm,int size)throws IOException{ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);h.put(new byte[]{'R','I','F','F'}).putInt(36+size).put(new byte[]{'W','A','V','E','f','m','t',' '}).putInt(16).putShort((short)1).putShort((short)1).putInt(RATE).putInt(RATE*2).putShort((short)2).putShort((short)16).put(new byte[]{'d','a','t','a'}).putInt(size);try(FileOutputStream out=new FileOutputStream(file)){out.write(h.array());out.write(pcm,0,size);}}
 void listen(){if(running||!file.exists())return;stopPlayer();try{player=new MediaPlayer();player.setDataSource(file.getAbsolutePath());player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());player.setOnCompletionListener(p->stopPlayer());player.prepare();player.start();stop.setEnabled(true);}catch(Exception e){stopPlayer();status.setText(e.toString());}}
 void stopPlayer(){if(player!=null){player.release();player=null;}if(!running&&stop!=null)stop.setEnabled(false);}
 @Override protected void onStop(){cancel=true;stopPlayer();super.onStop();}
 @Override protected void onDestroy(){cancel=true;stopPlayer();if(!running&&file!=null)file.delete();super.onDestroy();}
}
