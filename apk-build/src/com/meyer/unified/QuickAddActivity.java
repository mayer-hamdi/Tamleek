package com.meyer.unified;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;
/** Quick-add sheet from the home-screen widget: task, section, repeat, notification. */
public class QuickAddActivity extends Activity {
    static final String[] SEC_KEYS={"khalwa","sales","invest","brands","speech","reading","listen","work","content","gym","ideas","personal","review","other"};
    static final String[] SEC_NAMES={"الخلوة","سيلز","استثمار","براندات وفنادق","كلام","قراءة","سماع","شغل","محتوى","جيم","أفكار","شخصي","مراجعة","أخرى"};
    EditText text, interval;
    Spinner section, repeatKind;
    CheckBox repeatBox, notifyBox;
    Button fromBtn, toBtn, timeBtn;
    LinearLayout repeatOpts, notifyOpts;
    String fromIso, toIso="", timeStr="07:30";
    SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
    GradientDrawable bg(String fill,String stroke,int r){
        GradientDrawable d=new GradientDrawable(); d.setColor(Color.parseColor(fill));
        d.setCornerRadius(r*getResources().getDisplayMetrics().density);
        d.setStroke((int)getResources().getDisplayMetrics().density,Color.parseColor(stroke)); return d;
    }
    TextView label(String s){ TextView t=new TextView(this); t.setText(s);
        t.setTextColor(Color.parseColor("#9FB3C8")); t.setTextSize(13);
        t.setPadding(0,18,0,6); return t; }
    Button btn(String s,boolean primary){ Button b=new Button(this); b.setText(s);
        b.setTextColor(Color.parseColor(primary?"#0B141D":"#8EB4F0")); b.setTextSize(15);
        b.setBackground(bg(primary?"#8EB4F0":"#16263D",primary?"#B9D2FA":"#3D5A80",12));
        b.setAllCaps(false); return b; }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        fromIso=MeyerWidget.logicalTodayIso();
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#070B0E"));
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad=(int)(18*getResources().getDisplayMetrics().density);
        root.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(this); title.setText("🔑 مهمة جديدة — Meyer Life");
        title.setTextColor(Color.parseColor("#8EB4F0")); title.setTextSize(20);
        title.setTypeface(null,android.graphics.Typeface.BOLD); root.addView(title);
        root.addView(label("المهمة"));
        text=new EditText(this); text.setHint("اكتب المهمة…");
        text.setTextColor(Color.parseColor("#F2F6FC")); text.setHintTextColor(Color.parseColor("#7E93AB"));
        text.setBackground(bg("#111820","#2C4258",12)); text.setPadding(pad,pad,pad,pad);
        root.addView(text);
        root.addView(label("السكشن"));
        section=new Spinner(this);
        section.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,SEC_NAMES));
        section.setBackground(bg("#111820","#2C4258",12)); root.addView(section);
        repeatBox=new CheckBox(this); repeatBox.setText("🔁 تتكرر");
        repeatBox.setTextColor(Color.parseColor("#F2F6FC")); repeatBox.setTextSize(16);
        root.addView(repeatBox);
        repeatOpts=new LinearLayout(this); repeatOpts.setOrientation(LinearLayout.VERTICAL);
        repeatOpts.setVisibility(View.GONE);
        repeatOpts.addView(label("التكرار"));
        repeatKind=new Spinner(this);
        repeatKind.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"كل يوم","كل أسبوع","كل كام يوم…"}));
        repeatKind.setBackground(bg("#111820","#2C4258",12)); repeatOpts.addView(repeatKind);
        repeatOpts.addView(label("كل كام يوم؟ (لو اخترت كل كام يوم)"));
        interval=new EditText(this); interval.setText("3");
        interval.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        interval.setTextColor(Color.parseColor("#F2F6FC"));
        interval.setBackground(bg("#111820","#2C4258",12)); interval.setPadding(pad,12,pad,12);
        repeatOpts.addView(interval);
        LinearLayout dates=new LinearLayout(this); dates.setOrientation(LinearLayout.HORIZONTAL);
        fromBtn=btn("من: "+fromIso,false); toBtn=btn("لحد: من غير نهاية",false);
        dates.addView(fromBtn,new LinearLayout.LayoutParams(0,-2,1));
        dates.addView(toBtn,new LinearLayout.LayoutParams(0,-2,1));
        repeatOpts.addView(dates); root.addView(repeatOpts);
        repeatBox.setOnCheckedChangeListener((v,c)->repeatOpts.setVisibility(c?View.VISIBLE:View.GONE));
        fromBtn.setOnClickListener(v->pickDate(true));
        toBtn.setOnClickListener(v->pickDate(false));
        notifyBox=new CheckBox(this); notifyBox.setText("🔔 تنبيه");
        notifyBox.setTextColor(Color.parseColor("#F2F6FC")); notifyBox.setTextSize(16);
        root.addView(notifyBox);
        notifyOpts=new LinearLayout(this); notifyOpts.setOrientation(LinearLayout.VERTICAL);
        notifyOpts.setVisibility(View.GONE);
        notifyOpts.addView(label("وقت التنبيه (بيتكرر مع تكرار المهمة)"));
        timeBtn=btn("⏰ "+timeStr,false); notifyOpts.addView(timeBtn); root.addView(notifyOpts);
        notifyBox.setOnCheckedChangeListener((v,c)->notifyOpts.setVisibility(c?View.VISIBLE:View.GONE));
        timeBtn.setOnClickListener(v->{
            String[] p=timeStr.split(":");
            new TimePickerDialog(this,(view,h,m)->{
                timeStr=String.format(Locale.US,"%02d:%02d",h,m); timeBtn.setText("⏰ "+timeStr);
            },Integer.parseInt(p[0]),Integer.parseInt(p[1]),true).show();
        });
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0,28,0,0);
        Button save=btn("احفظ المهمة",true), cancel=btn("إلغاء",false);
        row.addView(save,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(row);
        save.setOnClickListener(v->save());
        cancel.setOnClickListener(v->finish());
        scroll.addView(root); setContentView(scroll);
    }
    void pickDate(boolean isFrom){
        Calendar c=Calendar.getInstance();
        try{ c.setTime(iso.parse(isFrom?fromIso:(toIso.isEmpty()?fromIso:toIso))); }catch(Exception ignored){}
        new DatePickerDialog(this,(view,y,m,d)->{
            Calendar s=Calendar.getInstance(); s.set(y,m,d);
            if(isFrom){ fromIso=iso.format(s.getTime()); fromBtn.setText("من: "+fromIso); }
            else{ toIso=iso.format(s.getTime()); toBtn.setText("لحد: "+toIso); }
        },c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();
    }
    void save(){
        String t=text.getText().toString().trim();
        if(t.isEmpty()){ Toast.makeText(this,"اكتب المهمة الأول",Toast.LENGTH_SHORT).show(); return; }
        String sec=SEC_KEYS[section.getSelectedItemPosition()];
        String secName=SEC_NAMES[section.getSelectedItemPosition()];
        String repeat="none"; int iv=1;
        if(repeatBox.isChecked()){
            int k=repeatKind.getSelectedItemPosition();
            repeat=k==0?"daily":k==1?"weekly":"custom";
            iv=k==0?1:k==1?7:Math.max(2,parseInt(interval.getText().toString(),3));
        }
        String id="c"+System.currentTimeMillis();
        try{
            SharedPreferences p=getSharedPreferences("meyer_widget",MODE_PRIVATE);
            JSONArray pending; try{pending=new JSONArray(p.getString("pending","[]"));}catch(Exception e){pending=new JSONArray();}
            JSONObject a=new JSONObject();
            a.put("type","add"); a.put("id",id); a.put("text",t); a.put("sec",sec);
            a.put("repeat",repeat); a.put("interval",iv);
            a.put("from",fromIso); a.put("to",toIso);
            a.put("notify",notifyBox.isChecked()); a.put("time",timeStr);
            a.put("date",MeyerWidget.logicalTodayIso());
            pending.put(a);
            // show in widget immediately if it occurs today
            JSONArray tasks; try{tasks=new JSONArray(p.getString("tasks_json","[]"));}catch(Exception e){tasks=new JSONArray();}
            String today=MeyerWidget.logicalTodayIso();
            boolean occurs=today.compareTo(fromIso)>=0&&(toIso.isEmpty()||today.compareTo(toIso)<=0);
            if(occurs&&!repeat.equals("none")){
                try{ long diff=(iso.parse(today).getTime()-iso.parse(fromIso).getTime())/86400000L;
                     occurs=diff>=0&&diff%iv==0; }catch(Exception ignored){}
            }
            if(occurs){
                JSONObject task=new JSONObject();
                task.put("src","daily"); task.put("id",id); task.put("date",today);
                task.put("cat",secName); task.put("sec",sec); task.put("text",t);
                task.put("done",false); task.put("section","daily");
                tasks.put(task);
            }
            p.edit().putString("pending",pending.toString())
                    .putString("tasks_json",tasks.toString()).apply();
            if(notifyBox.isChecked()){
                String[] parts=timeStr.split(":");
                Calendar when=Calendar.getInstance();
                try{ when.setTime(iso.parse(fromIso)); }catch(Exception ignored){}
                when.set(Calendar.HOUR_OF_DAY,Integer.parseInt(parts[0]));
                when.set(Calendar.MINUTE,Integer.parseInt(parts[1]));
                when.set(Calendar.SECOND,0); when.set(Calendar.MILLISECOND,0);
                int repeatDays=repeat.equals("none")?0:iv;
                while(when.getTimeInMillis()<=System.currentTimeMillis()&&repeatDays>0)
                    when.add(Calendar.DAY_OF_YEAR,repeatDays);
                long until=0;
                if(!toIso.isEmpty()){ try{until=iso.parse(toIso).getTime()+30L*3600000L-1;}catch(Exception ignored){} }
                if(when.getTimeInMillis()>System.currentTimeMillis())
                    ReminderReceiver.scheduleRule(this,"rule:"+id,t,when.getTimeInMillis(),repeatDays,until);
            }
        }catch(Exception e){
            Toast.makeText(this,"حصلت مشكلة، حاول تاني",Toast.LENGTH_SHORT).show(); return;
        }
        MeyerWidget.updateAll(this);
        Toast.makeText(this,"اتحفظت المهمة ✅",Toast.LENGTH_SHORT).show();
        finish();
    }
    int parseInt(String s,int def){ try{return Integer.parseInt(s.trim());}catch(Exception e){return def;} }
}
