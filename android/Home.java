package kr.ax.radio;
import android.app.*;
import android.app.job.*;
import android.os.*;
import android.content.*;
import android.widget.*;
import android.view.*;
import android.net.Uri;
import android.graphics.Color;

public class Home extends Activity {
 LinearLayout body;TextView status;EditText input;JobScheduler scheduler;
 int dp(int v){return (int)(v*getResources().getDisplayMetrics().density);}
 TextView label(String s,int size){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(Color.rgb(19,46,66));t.setPadding(0,dp(10),0,dp(10));body.addView(t);return t;
 }
 void button(String s,View.OnClickListener click){
  Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(click);body.addView(b,-1,dp(56));
 }
 void fetch(String day){
  if(!Sync.prefs(this).contains("auth")){status.setText("먼저 토큰을 저장하세요.");return;}
  status.setText("확인 중…");
  new Thread(()->{
   String result=Sync.download(this,day);
   runOnUiThread(()->status.setText(result));
  }).start();
 }
 protected void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  scheduler=getSystemService(JobScheduler.class);
  ScrollView scroll=new ScrollView(this);
  body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(24),dp(44),dp(24),dp(36));
  scroll.addView(body);setContentView(scroll);
  label("AX  /  MORNING RADIO",14);
  label("출근길 브리핑",30);
  label("내 파일  ›  다운로드  ›  AX\n매일 한국 날짜 기준 · 모바일 데이터 사용 가능",15);
  status=label(scheduler.getPendingJob(17)==null?"자동 저장 꺼짐":"자동 저장 켜짐\n"+Sync.prefs(this).getString("status","다음 확인 대기 중"),16);
  button("저장된 토큰으로 샘플 확인",v->fetch("sample"));
  button("오늘 브리핑 받기",v->fetch(Sync.today()));
  button("마지막 파일 재생",v->{
   try{
    String uri=Sync.prefs(this).getString("last",null);
    if(uri==null)throw new IllegalStateException();
    startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri),"audio/mpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
   }catch(Exception e){status.setText("재생할 파일 또는 앱이 없습니다.");}
  });
  label("GitHub 연결",20);
  label("ax-daily-briefing 전용 Contents 읽기 토큰을 입력하세요. 저장하면 약 15분 간격으로 새 파일을 확인합니다.",14);
  input=new EditText(this);input.setHint("github_pat_…");input.setInputType(129);input.setSingleLine();input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);body.addView(input);
  button("저장하고 샘플 받기",v->{
   String key=input.getText().toString().trim();
   if(!key.matches("github_pat_[a-zA-Z0-9_]+")){status.setText("Fine-grained 토큰을 확인하세요.");return;}
   try{
    Sync.vault(this,key);input.setText("");
    int result=scheduler.schedule(new JobInfo.Builder(17,new ComponentName(this,Sync.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(900000L).build());
    if(result!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException();
    if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    fetch("sample");
   }catch(Exception e){status.setText("설정 저장 실패");}
  });
  button("자동 저장 끄고 토큰 삭제",v->{
   scheduler.cancel(17);Sync.prefs(this).edit().remove("auth").apply();status.setText("자동 저장 꺼짐");
  });
 }
}
