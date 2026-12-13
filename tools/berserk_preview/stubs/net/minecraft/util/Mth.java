package net.minecraft.util;
public class Mth { public static final float DEG_TO_RAD=(float)Math.PI/180f, RAD_TO_DEG=180f/(float)Math.PI, PI=(float)Math.PI;
 public static float clamp(float v,float a,float b){return v<a?a:Math.min(v,b);} public static float lerp(float f,float a,float b){return a+f*(b-a);}
 public static float sin(float x){return (float)Math.sin(x);} public static float cos(float x){return (float)Math.cos(x);} }
