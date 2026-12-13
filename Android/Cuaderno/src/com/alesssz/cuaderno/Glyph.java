package com.alesssz.cuaderno;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Scalable stroke icons with original geometric containers. */
final class Glyph extends View {
    final String type;
    final int ink, fill, shape;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path mark = new Path(), background = new Path();
    Glyph(Context c, String name, int color, int bg, int mask) {
        super(c); type = name; ink = color; fill = bg; shape = mask;
        paint.setStrokeJoin(Paint.Join.ROUND); paint.setStrokeCap(Paint.Cap.ROUND);
        if (mask > 0) {
            int lobes = mask == 1 ? 6 : 4;
            for (int i=0;i<=96;i++) {
                double a = Math.PI * i / 48.0;
                double radius = mask == 1 ? 11.15 + .72*Math.cos(lobes*a) : 11.3 - 1.0*Math.cos(lobes*a);
                float x = (float)(12+Math.cos(a)*radius), y = (float)(12+Math.sin(a)*radius);
                if (i == 0) background.moveTo(x,y); else background.lineTo(x,y);
            }
            background.close();
        }
        switch (name) {
            case "menu": lines(3,6,21,6); lines(3,12,21,12); lines(3,18,21,18); break;
            case "back": lines(11,5,4,12,11,19); lines(4,12,20,12); break;
            case "next": lines(9,6,15,12,9,18); break;
            case "out": lines(5,19,19,5); lines(6,5,19,5,19,18); break;
            case "down": lines(6,9,12,15,18,9); break;
            case "user": circle(12,8,4); mark.moveTo(4,21); mark.cubicTo(4,12,20,12,20,21); break;
            case "close": lines(6,6,18,18); lines(18,6,6,18); break;
            case "check": lines(4,13,9,18,20,6); break;
            case "add": lines(5,12,19,12); lines(12,5,12,19); break;
            case "chat": lines(3,4,18,4,18,15,8,15,3,19,3,4); lines(21,8,21,21,17,18,11,18); lines(7,8,14,8); lines(7,11,11,11); break;
            case "models": lines(2,7,12,2,22,7,12,12,2,7); lines(2,12,12,17,22,12); lines(2,17,12,22,22,17); break;
            case "globe": circle(12,12,9); mark.addOval(8,3,16,21,Path.Direction.CW); lines(3,12,21,12); break;
            case "note": lines(5,3,19,3,19,15,13,21,5,21,5,3); lines(13,21,13,15,19,15); lines(8,8,16,8); lines(8,11,13,11); break;
            case "clock": mark.addArc(3,3,21,21,211,310); lines(3,3,3,9,9,9); lines(12,7,12,12,16,14); break;
            case "calc": box(4,2,20,22); lines(8,7,16,7); lines(8,12,12,12); lines(10,10,10,14); lines(8,18,12,18); lines(16,11,16,18); break;
            case "prompt": box(3,3,10,10); box(14,14,21,21); box(3,14,10,21); lines(17,2,18.7f,5.3f,22,7,18.7f,8.7f,17,12,15.3f,8.7f,12,7,15.3f,5.3f,17,2); break;
            case "bell": mark.moveTo(4,17); mark.quadTo(6,15,6,10); mark.cubicTo(6,2,18,2,18,10); mark.quadTo(18,15,20,17); mark.close(); lines(12,2,12,4); mark.moveTo(10,20); mark.quadTo(12,23,14,20); break;
            case "settings": circle(12,12,3); circle(12,12,7); for(int i=0;i<8;i++) {
                double a = i*Math.PI/4; float x=(float)Math.cos(a),y=(float)Math.sin(a);
                lines(12+7*x,12+7*y,12+10*x,12+10*y);
            } break;
            case "send": lines(5,11,12,4,19,11); lines(12,4,12,20); break;
            case "copy": box(8,8,21,21); lines(4,16,3,16,3,3,16,3,16,4); break;
            case "delete": lines(3,6,21,6); lines(6,6,7,21,17,21,18,6); lines(9,6,9,3,15,3,15,6); lines(10,10,10,17); lines(14,10,14,17); break;
            case "device": box(5,2,19,22); lines(10,18,14,18); break;
            case "stop": box(6,6,18,18); break;
            case "file": lines(12,3,12,15); lines(7,10,12,15,17,10); lines(4,16,4,20,20,20,20,16); break;
            case "search": circle(10,10,7); lines(15,15,21,21); break;
            case "shield": lines(12,2,20,5,20,11); mark.quadTo(20,18,12,22); mark.quadTo(4,18,4,11); mark.lineTo(4,5); mark.close(); lines(8,11,11,14,16,9); break;
        }
    }
    void box(float l,float t,float r,float b) { mark.addRoundRect(l,t,r,b,1.8f,1.8f,Path.Direction.CW); }
    void circle(float x,float y,float r) { mark.addCircle(x,y,r,Path.Direction.CW); }
    void lines(float... q) { mark.moveTo(q[0],q[1]); for(int i=2;i<q.length;i+=2) mark.lineTo(q[i],q[i+1]); }
    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(getWidth(),getHeight())/24f;
        c.translate(getWidth()/2f,getHeight()/2f); c.scale(scale,scale); c.translate(-12,-12);
        if (fill != 0) {
            paint.setColor(fill); paint.setStyle(Paint.Style.FILL);
            if (shape == 0) c.drawCircle(12,12,12,paint); else c.drawPath(background,paint);
            c.scale(.61f,.61f,12,12);
        }
        paint.setColor(ink); paint.setStrokeWidth(type.equals("settings")?2.6f:1.9f);
        paint.setStyle(type.equals("stop")?Paint.Style.FILL:Paint.Style.STROKE);
        c.drawPath(mark,paint);
    }
}
