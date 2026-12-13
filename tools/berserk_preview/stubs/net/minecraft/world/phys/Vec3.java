package net.minecraft.world.phys;
public class Vec3 { public final double x,y,z; public Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
 public Vec3 add(Vec3 o){return new Vec3(x+o.x,y+o.y,z+o.z);} public Vec3 add(double a,double b,double c){return new Vec3(x+a,y+b,z+c);} public Vec3 scale(double s){return new Vec3(x*s,y*s,z*s);} }
