import com.underworld.mod.core.*;
import java.nio.file.*;
import java.util.*;
public class RestaurantTest {
  static void ok(boolean c,String m){ if(!c) throw new AssertionError(m); }
  /** Runs days with restocking; returns {served, walkouts seen as 1-star, largest queue}. */
  static int[] run(Simulation s,int days){ int served=0,max=0;
    for(int i=0;i<1440*days;i++){ s.step(); max=Math.max(max,s.shop.orders.size());
      if(i%200==0) for(Types.Pizza p:Types.Pizza.values()) if(s.shop.stock.get(p)<5){ s.shop.cash+=100; s.shop.restock(p,5); } }
    for(var r:s.shop.reports) served+=r.served(); return new int[]{served,0,max}; }
  public static void main(String[] a) throws Exception {
    int nobody=0, team=0, max=0;
    for(int seed=1;seed<=8;seed++){
      Simulation e=Simulation.create(seed,30); var r=run(e,14); nobody+=r[0]; ok(r[2]==0,"customers came to an unattended shop");
      Simulation s=Simulation.create(seed,30); Shop.Role[] roles={Shop.Role.CASHIER,Shop.Role.COOK,Shop.Role.WAITER,Shop.Role.CLEANER};
      int i=0; for(int id=1;id<=30&&i<4;id++) if(s.hire(id)){ while(s.shop.staffFor(id).role!=roles[i]) s.nextRole(id); i++; }
      var t=run(s,14); team+=t[0]; max=Math.max(max,t[2]);
    }
    ok(team>0,"specialist team served nobody"); ok(max<=MapData.SEATS.length,"more orders than seats");

    // the manual loop: order -> cook -> serve, in that order only
    Simulation m=Simulation.create(3,30); m.playerAtShop=true; int guard=0;
    while(m.shop.orders.isEmpty()){ m.step(); ok(++guard<200000,"no customer ever came"); }
    Shop.Order o=m.shop.orders.get(0); int c=o.customer, cash=m.shop.cash;
    ok(o.state==Shop.State.ARRIVED,"starts unordered"); ok(!m.serveOrder(c),"cannot serve first");
    ok(m.takeOrder(c)&&!m.takeOrder(c),"take once"); m.cook(2,50); m.cook(2,50); ok(o.state==Shop.State.READY,"cooked");
    ok(m.serveOrder(c),"serve"); for(int i=0;i<20;i++) m.step();
    ok(m.order(c)==null&&m.shop.cash>cash&&!m.shop.reviews.isEmpty(),"paid and reviewed");

    int id=1; while(!m.hire(id)) id++;
    m.nextRole(id); Simulation n=SaveCodec.load(SaveCodec.save(m));
    ok(n.shop.staffFor(id).role==Shop.Role.CASHIER&&n.shop.reviews.equals(m.shop.reviews),"roles and reviews saved");
    ok(n.fire(id)&&n.shop.staffFor(id)==null,"fire");

    Simulation old=SaveCodec.load(Files.readAllBytes(Path.of(a[0])));
    ok(old.shop.staff.size()==2&&old.shop.orders.size()==1&&old.shop.cash==-6&&old.shop.staff.get(0).role==Shop.Role.ALLROUNDER,"0.4.0-alpha.1 save");
    for(int i=0;i<3000;i++) old.step();
    System.out.println("PASS restaurant: served unattended="+nobody+" with team="+team+" longest queue="+max);
  }
}
