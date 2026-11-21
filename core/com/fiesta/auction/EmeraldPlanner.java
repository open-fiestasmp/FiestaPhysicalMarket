package com.fiesta.auction;
import java.util.*;
/** Pure inventory planner; caller must journal and apply resulting slots safely. */
public final class EmeraldPlanner {
 public static final class Slot {
  public String kind; public int amount; public boolean plain;
  public Slot(String kind,int amount,boolean plain){this.kind=kind;this.amount=amount;this.plain=plain;}
  public Slot copy(){return new Slot(kind,amount,plain);}
 }
 public static final class Result {public final boolean success;public final List<Slot> slots;private Result(boolean ok,List<Slot> slots){this.success=ok;this.slots=slots;}}
 private static List<Slot> copy(List<Slot> in){List<Slot> out=new ArrayList<>();for(Slot s:in)out.add(s==null?null:s.copy());return out;}
 private static boolean add(List<Slot> slots,long amount){
  for(Slot s:slots)if(s!=null&&s.plain&&"emerald".equals(s.kind)&&s.amount<64){int n=(int)Math.min(amount,64-s.amount);s.amount+=n;amount-=n;if(amount==0)return true;}
  for(int i=0;i<slots.size()&&amount>0;i++)if(slots.get(i)==null){int n=(int)Math.min(amount,64);slots.set(i,new Slot("emerald",n,true));amount-=n;}
  return amount==0;
 }
 public static Result give(List<Slot> input,long amount){if(amount<=0)return new Result(false,copy(input));List<Slot> out=copy(input);return add(out,amount)?new Result(true,out):new Result(false,copy(input));}
 public static Result take(List<Slot> input,long amount){
  if(amount<=0)return new Result(false,copy(input));List<Slot> out=copy(input);long remain=amount;
  for(int i=0;i<out.size()&&remain>0;i++){Slot s=out.get(i);if(s==null||!s.plain||!"emerald".equals(s.kind))continue;int n=(int)Math.min(remain,s.amount);s.amount-=n;remain-=n;if(s.amount==0)out.set(i,null);}
  long blocks=remain/9+(remain%9==0?0:1);long taken=0;
  for(int i=0;i<out.size()&&taken<blocks;i++){Slot s=out.get(i);if(s==null||!s.plain||!"emerald_block".equals(s.kind))continue;int n=(int)Math.min(blocks-taken,s.amount);s.amount-=n;taken+=n;if(s.amount==0)out.set(i,null);}
  if(taken<blocks)return new Result(false,copy(input));
  long change=blocks*9-remain;if(change>0&&!add(out,change))return new Result(false,copy(input));
  return new Result(true,out);
 }
}
