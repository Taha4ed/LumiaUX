package io.github.taha4ed.lumiaux;

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;

// Adapter for CherryPick Icons 0.3.3 LiquidGlassShader and GlassStyle (GPL-3.0).
final class CherryLens {
    private final Context context;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RuntimeShader shader;
    private Bitmap source;
    private float d, corner;
    private boolean failed;
    CherryLens(Context context) { this.context=context.getApplicationContext(); }

    boolean prepare(Canvas canvas, Bitmap bitmap, float diameter, float rounding,
                    int bend, int dispersion, int light, int relief, float pulse) {
        if (failed || Build.VERSION.SDK_INT<33 || !canvas.isHardwareAccelerated() || diameter<=0) return false;
        try {
            if (shader==null) {
                try (InputStream in=context.getAssets().open("cherry.agsl")) {
                    shader=new RuntimeShader(new String(in.readAllBytes(),StandardCharsets.UTF_8));
                }
                // The canvas supplies the antialiased shape. Mask alpha is one inside.
                Shader mask=new LinearGradient(0,0,1,1,Color.WHITE,Color.WHITE,Shader.TileMode.CLAMP);
                shader.setInputShader("mask",mask);
                shader.setInputShader("contour",mask);
                for(String key:new String[]{"useContour","smoothLens","smoothRadius","kyantDepth","widgetRefraction","wallpaperBloom"})
                    shader.setFloatUniform(key,0f);
                shader.setFloatUniform("wallpaperSpread",0f,0f);
                shader.setFloatUniform("shapeBox",.5f,.5f,.5f,.5f);
                shader.setFloatUniform("rowR",1,0,0,0);
                shader.setFloatUniform("rowG",0,1,0,0);
                shader.setFloatUniform("rowB",0,0,1,0);
                shader.setFloatUniform("bias",0,0,0);
                shader.setFloatUniform("kyantVibrancy",1.04f);
                paint.setShader(shader);
            }
            if(source!=bitmap) {
                BitmapShader input=new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                input.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                shader.setInputShader("backdrop",input);
                source=bitmap;
            }
            d=diameter;
            corner=d*rounding;
            shader.setFloatUniform("size",d,d);
            shader.setFloatUniform("contourSize",d,d);
            shader.setFloatUniform("rounding",rounding);
            shader.setFloatUniform("kyantBand",d*(.025f+74*.00225f));
            shader.setFloatUniform("kyantAmount",d*bend*.0018f*(1+.18f*pulse));
            float depth=relief*.01f;
            shader.setFloatUniform("kyantLight",light*.0035f*(1-depth*.7f));
            shader.setFloatUniform("surfaceReflection",depth*light*.01f);
            shader.setFloatUniform("wallpaperBloom",depth*.24f);
            shader.setFloatUniform("kyantVibrancy",1.04f+depth*.11f);
            shader.setFloatUniform("kyantDispersion",dispersion*.01f);
            return true;
        } catch(IOException | RuntimeException | LinkageError error) {
            android.util.Log.w("CherryLens","GPU lens unavailable",error);
            failed=true;
            return false;
        }
    }

    void draw(Canvas c,float cx,float cy,float scale,float ox,float oy) {
        float x=cx-d*.5f, y=cy-d*.5f;
        shader.setFloatUniform("wallpaperSpread",d*.055f/scale,d*.055f/scale);
        shader.setFloatUniform("crop",(x-ox)/scale,(y-oy)/scale,d/scale,d/scale);
        int saved=c.save();
        c.translate(x,y);
        c.drawRoundRect(0,0,d,d,corner,corner,paint);
        c.restoreToCount(saved);
    }
}
