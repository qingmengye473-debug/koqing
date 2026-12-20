package com.delta.harmonicapractice;

import android.app.Service;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

public class GameOverlayService extends Service {
    public static final String ACTION_START="com.delta.harmonicapractice.OVERLAY_START";
    public static final String ACTION_UPDATE="com.delta.harmonicapractice.OVERLAY_UPDATE";
    public static final String ACTION_CONTROL="com.delta.harmonicapractice.OVERLAY_CONTROL";
    public static final String ACTION_CLOSED="com.delta.harmonicapractice.OVERLAY_CLOSED";
    public static final String EXTRA_DATA="chartData";
    private WindowManager wm;
    private ChartView chart;
    private View controls, bubble;
    private WindowManager.LayoutParams chartParams, controlParams;
    private boolean collapsed=false;
    private int startX,startY; private float touchX,touchY;

    @Override public void onCreate(){super.onCreate();wm=(WindowManager)getSystemService(WINDOW_SERVICE);}
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        if(intent==null)return START_NOT_STICKY;
        String action=intent.getAction();
        if(ACTION_UPDATE.equals(action)){if(chart!=null)chart.setData(intent.getStringExtra(EXTRA_DATA));return START_NOT_STICKY;}
        if(ACTION_START.equals(action)){if(chart==null)createWindows();chart.setData(intent.getStringExtra(EXTRA_DATA));}
        return START_NOT_STICKY;
    }
    private GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));d.setStroke(dp(1),0x99f4b7d2);return d;}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(Color.WHITE);t.setTextSize(size);t.setGravity(Gravity.CENTER);return t;}
    private WindowManager.LayoutParams lp(int w,int h,int flags){
        return new WindowManager.LayoutParams(w,h,Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,flags,PixelFormat.TRANSLUCENT);
    }
    private void createWindows(){
        chart=new ChartView();
        int pass=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        chartParams=lp(-1,-1,pass);chartParams.gravity=Gravity.TOP|Gravity.START;chartParams.x=0;chartParams.y=0;
        wm.addView(chart,chartParams);

        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(7),dp(5),dp(7),dp(6));box.setBackground(bg(0xee261a32));
        TextView header=text("⛩ 音游辅助   ⋮",12);header.setBackground(bg(0xff493044));box.addView(header,new LinearLayout.LayoutParams(-1,dp(34)));
        TextView align=text("对齐按键位置",12);align.setBackground(bg(0xff80506c));LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,dp(36));ap.topMargin=dp(5);box.addView(align,ap);
        TextView pause=text("暂停 / 继续",11);pause.setBackground(bg(0xff493044));LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(32));pp.topMargin=dp(4);box.addView(pause,pp);
        TextView fold=text("收起控制栏",11);fold.setTextColor(0xffffddec);box.addView(fold,new LinearLayout.LayoutParams(-1,dp(28)));
        TextView close=text("关闭辅助",11);close.setTextColor(0xffffb8c8);box.addView(close,new LinearLayout.LayoutParams(-1,dp(28)));
        controls=box;
        int touch=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        controlParams=lp(dp(164),WindowManager.LayoutParams.WRAP_CONTENT,touch);controlParams.gravity=Gravity.TOP|Gravity.END;controlParams.x=dp(10);controlParams.y=dp(80);
        wm.addView(controls,controlParams);
        bubble=text("♫",18);bubble.setBackground(bg(0xee75445f));
        header.setOnTouchListener((v,e)->drag(e));
        align.setOnClickListener(v->sendControl("alignStart"));
        pause.setOnClickListener(v->sendControl("pause"));
        fold.setOnClickListener(v->setCollapsed(true));
        close.setOnClickListener(v->{sendBroadcast(new Intent(ACTION_CLOSED).setPackage(getPackageName()));stopSelf();});
        bubble.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN){startX=controlParams.x;startY=controlParams.y;touchX=e.getRawX();touchY=e.getRawY();return true;}if(e.getAction()==MotionEvent.ACTION_MOVE){controlParams.x=startX-(int)(e.getRawX()-touchX);controlParams.y=startY+(int)(e.getRawY()-touchY);try{wm.updateViewLayout(bubble,controlParams);}catch(Exception ignored){}return true;}if(e.getAction()==MotionEvent.ACTION_UP){float moved=Math.abs(e.getRawX()-touchX)+Math.abs(e.getRawY()-touchY);if(moved<dp(12))setCollapsed(false);return true;}return true;});
        bubble.setOnClickListener(v->setCollapsed(false));
    }
    private boolean drag(MotionEvent e){
        if(e.getAction()==MotionEvent.ACTION_DOWN){startX=controlParams.x;startY=controlParams.y;touchX=e.getRawX();touchY=e.getRawY();return true;}
        if(e.getAction()==MotionEvent.ACTION_MOVE){controlParams.x=startX-(int)(e.getRawX()-touchX);controlParams.y=startY+(int)(e.getRawY()-touchY);try{wm.updateViewLayout(controls,controlParams);}catch(Exception ignored){}return true;}
        return e.getAction()==MotionEvent.ACTION_UP;
    }
    private void setCollapsed(boolean value){
        if(collapsed==value||controls==null)return;collapsed=value;
        if(value){wm.removeView(controls);controls=null;controlParams.width=dp(48);controlParams.height=dp(48);wm.addView(bubble,controlParams);}
        else{wm.removeView(bubble);bubble=null;createControlWindow();}
    }
    private void createControlWindow(){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(7),dp(5),dp(7),dp(6));box.setBackground(bg(0xee261a32));
        TextView header=text("⛩ 音游辅助   ⋮",12);header.setBackground(bg(0xff493044));box.addView(header,new LinearLayout.LayoutParams(-1,dp(34)));
        TextView align=text("对齐完成 / 开始演奏",12);align.setBackground(bg(0xff80506c));LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,dp(36));ap.topMargin=dp(5);box.addView(align,ap);
        TextView pause=text("暂停 / 继续",11);pause.setBackground(bg(0xff493044));LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(32));pp.topMargin=dp(4);box.addView(pause,pp);
        TextView fold=text("收起控制栏",11);box.addView(fold,new LinearLayout.LayoutParams(-1,dp(28)));
        TextView close=text("关闭辅助",11);close.setTextColor(0xffffb8c8);box.addView(close,new LinearLayout.LayoutParams(-1,dp(28)));
        controls=box;int touch=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        controlParams=lp(dp(164),WindowManager.LayoutParams.WRAP_CONTENT,touch);controlParams.gravity=Gravity.TOP|Gravity.END;controlParams.x=dp(10);controlParams.y=dp(80);wm.addView(controls,controlParams);
        header.setOnTouchListener((v,e)->drag(e));align.setOnClickListener(v->sendControl("alignStart"));pause.setOnClickListener(v->sendControl("pause"));fold.setOnClickListener(v->setCollapsed(true));
        close.setOnClickListener(v->{sendBroadcast(new Intent(ACTION_CLOSED).setPackage(getPackageName()));stopSelf();});
    }
    private void sendControl(String c){Intent i=new Intent(ACTION_CONTROL).setPackage(getPackageName());i.putExtra("command",c);sendBroadcast(i);}
    @Override public void onDestroy(){try{if(chart!=null)wm.removeView(chart);}catch(Exception ignored){}try{if(controls!=null)wm.removeView(controls);}catch(Exception ignored){}try{if(bubble!=null)wm.removeView(bubble);}catch(Exception ignored){}chart=null;controls=null;bubble=null;super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}

    private class ChartView extends View{
        private final Paint p=new Paint(3);private JSONArray notes=new JSONArray(),switches=new JSONArray();private double now=0,duration=1;private boolean align=true;
        ChartView(){super(GameOverlayService.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void setData(String raw){try{JSONObject o=new JSONObject(raw==null?"{}":raw);now=o.optDouble("now",0);duration=Math.max(.1,o.optDouble("duration",1));align=o.optBoolean("align",true);notes=o.optJSONArray("notes");if(notes==null)notes=new JSONArray();switches=o.optJSONArray("switches");if(switches==null)switches=new JSONArray();postInvalidate();}catch(Exception ignored){}}
        void line(Canvas c,float x1,float y1,float x2,float y2,int color,float width){p.setColor(color);p.setStrokeWidth(width);p.setStyle(Paint.Style.STROKE);c.drawLine(x1,y1,x2,y2,p);p.setStyle(Paint.Style.FILL);}
        void label(Canvas c,String s,float x,float y,float size,int color){p.setColor(color);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);c.drawText(s,x,y,p);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            float top=h*.12f,bottom=h*.76f,line1=h*.72f,line2=h*.88f,lane=w/8f;
            p.setColor(0x33130b20);c.drawRect(0,top,w,bottom,p);
            for(int i=0;i<=8;i++)line(c,i*lane,top,i*lane,bottom,0x55f4c5dd,1);
            if(align){label(c,"演奏前对齐 · 确认每条轨道对应的三角洲口琴按键",w/2,Math.max(24,top-12),14,0xffffe6f1);
                for(int i=0;i<8;i++){float x=(i+.5f)*lane;label(c,i==7?"i":String.valueOf(i+1),x,bottom+28,Math.min(20,lane*.42f),0xffffe8f2);}}
            else{label(c,"音符轨道",w/2,Math.max(20,top-8),11,0xfff7d6e6);}
            line(c,0,line1,w,line1,0xffffc5df,dp(2));line(c,0,line2,w,line2,0xffb98bea,dp(2));
            label(c,"八键音符",w*.08f,line1-8,10,0xffffd8e8);label(c,"升调 / 降调 / 原调",w*.16f,line2-8,10,0xffe0c8ff);
            double windowSec=3.0;for(int i=0;i<notes.length();i++){JSONObject n=notes.optJSONObject(i);if(n==null)continue;double t=n.optDouble("t",0),d=n.optDouble("d",.15);if(t<now-.2||t>now+windowSec)continue;int l=Math.max(0,Math.min(7,n.optInt("l",0)));float x=(l+.5f)*lane;float y=(float)(line1-(t-now)/windowSec*(line1-top));float tail=(float)(line1-(t+d-now)/windowSec*(line1-top));
                p.setColor(0xfff6b5d1);p.setShadowLayer(dp(8),0,0,0xffffa9d0);c.drawRoundRect(new RectF(x-lane*.28f,Math.min(y,tail),x+lane*.28f,Math.max(y,tail)+dp(10)),dp(8),dp(8),p);p.clearShadowLayer();}
            for(int i=0;i<switches.length();i++){JSONObject s=switches.optJSONObject(i);if(s==null)continue;double t=s.optDouble("t",0);if(t<now-.2||t>now+windowSec)continue;float x=w*.5f,y=(float)(line2-(t-now)/windowSec*(line2-top));p.setColor(0xffd5b2ff);PathTriangle(c,x,y,dp(14));label(c,s.optString("label","Flick"),x,y-dp(12),10,0xffffeaff);}
            if(align){p.setColor(0x5530182d);c.drawRoundRect(new RectF(w*.28f,h*.91f,w*.72f,h*.98f),dp(10),dp(10),p);label(c,"对齐后点击控制栏「开始演奏」",w/2,h*.955f,11,Color.WHITE);}
        }
        private void PathTriangle(Canvas c,float x,float y,float r){p.setColor(0xffd7b5ff);p.setStyle(Paint.Style.FILL);android.graphics.Path path=new android.graphics.Path();path.moveTo(x,y-r);path.lineTo(x+r,y+r);path.lineTo(x-r,y+r);path.close();c.drawPath(path,p);}
    }
}