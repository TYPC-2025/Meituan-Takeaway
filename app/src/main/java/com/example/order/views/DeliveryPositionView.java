package com.example.order.views;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.google.gson.*;
import java.util.*;
public class DeliveryPositionView extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final List<double[]> points=new ArrayList<>();private final List<String> labels=new ArrayList<>();
 public DeliveryPositionView(Context c){super(c);setMinimumHeight(280);}
 public DeliveryPositionView(Context c,android.util.AttributeSet attrs){super(c,attrs);setMinimumHeight(280);}
 public void setData(JsonObject data){points.clear();labels.clear();add(data,"pickupLatitude","pickupLongitude","商家");add(data,"destinationLatitude","destinationLongitude","收货点");if(data.has("position")){JsonObject p=data.getAsJsonObject("position");add(p,"latitude","longitude","骑手");}invalidate();}
 private void add(JsonObject p,String lat,String lon,String label){if(p.has(lat)&&p.has(lon)&&!p.get(lat).isJsonNull()&&!p.get(lon).isJsonNull()){points.add(new double[]{p.get(lon).getAsDouble(),p.get(lat).getAsDouble()});labels.add(label);}}
 @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawColor(Color.rgb(238,245,236));paint.setTextSize(28);paint.setColor(Color.DKGRAY);c.drawText("位置相对示意 · 无地图底图 / 非道路路线",18,36,paint);if(points.isEmpty()){c.drawText("等待配送坐标",20,100,paint);return;}double minX=points.get(0)[0],maxX=minX,minY=points.get(0)[1],maxY=minY;for(double[]p:points){minX=Math.min(minX,p[0]);maxX=Math.max(maxX,p[0]);minY=Math.min(minY,p[1]);maxY=Math.max(maxY,p[1]);}for(int i=0;i<points.size();i++){double[]p=points.get(i);float x=(float)(60+(p[0]-minX)/Math.max(maxX-minX,.001)*(getWidth()-160)),y=(float)(getHeight()-60-(p[1]-minY)/Math.max(maxY-minY,.001)*(getHeight()-150));paint.setColor(labels.get(i).equals("骑手")?Color.rgb(224,133,37):Color.rgb(45,103,65));c.drawCircle(x,y,13,paint);paint.setColor(Color.DKGRAY);c.drawText(labels.get(i),x+18,y+8,paint);}}
}
