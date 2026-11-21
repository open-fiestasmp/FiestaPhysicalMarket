import com.fiesta.auction.EmeraldPlanner;
import java.util.*;
public class EmeraldPlannerTest {
 static EmeraldPlanner.Slot s(String k,int n,boolean plain){return new EmeraldPlanner.Slot(k,n,plain);}
 static void ok(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] a){
  List<EmeraldPlanner.Slot> inv=new ArrayList<>(Arrays.asList(s("emerald",3,true),s("emerald_block",2,true),null));
  EmeraldPlanner.Result r=EmeraldPlanner.take(inv,7);ok(r.success,"take with change");ok(r.slots.get(0).amount==5&&r.slots.get(1).amount==1,"correct change");ok(inv.get(0).amount==3,"source not modified");
  ok(!EmeraldPlanner.take(inv,100).success,"insufficient funds");
  List<EmeraldPlanner.Slot> full=new ArrayList<>(Arrays.asList(s("emerald_block",64,true),s("stone",64,true)));
  ok(!EmeraldPlanner.take(full,1).success,"no room for change");
  List<EmeraldPlanner.Slot> custom=new ArrayList<>(Arrays.asList(s("emerald",10,false),null));ok(!EmeraldPlanner.take(custom,1).success,"custom emerald kept");
  ok(!EmeraldPlanner.give(full,1).success,"full inventory");
  List<EmeraldPlanner.Slot> partial=new ArrayList<>(Arrays.asList(s("emerald",63,true),null));EmeraldPlanner.Result g=EmeraldPlanner.give(partial,2);ok(g.success&&g.slots.get(0).amount==64&&g.slots.get(1).amount==1,"stack merging");
  System.out.println("Emerald planner tests passed: blocks, change, full inventory, custom data, insufficient funds.");
 }
}
