import com.underworld.mod.core.*;
import java.util.*;
public class StabilityTest {
  static void ok(boolean c,String m){ if(!c) throw new AssertionError(m); }
  public static void main(String[] a){
    Seating seats=new Seating(3);
    int x=seats.claim(10), y=seats.claim(11), z=seats.claim(12);
    ok(x!=y&&y!=z&&x!=z,"distinct"); ok(seats.claim(13)==-1,"full");
    seats.keepOnly(Set.of(11,12)); ok(seats.claim(11)==y&&seats.claim(12)==z,"others must not move");
    ok(seats.claim(13)==x,"freed seat reused");

    Simulation s=Simulation.create(5,30);
    for(int i=0;i<2000;i++) s.step();
    ok(SaveRepair.repair(s)==0,"healthy save untouched");
    s.npc(1).node=9999; s.npc(2).path.add(-4); s.npc(3).work=500;
    Shop.Order o=new Shop.Order(); o.customer=99; o.pizza=Types.Pizza.values()[0]; s.shop.orders.add(o);
    ok(SaveRepair.repair(s)==4,"four faults"); Simulation t=SaveCodec.load(SaveCodec.save(s));
    for(int i=0;i<3000;i++) t.step();

    // broke and out of stock: the supplier must get the shop going again
    Simulation b=Simulation.create(9,30);
    b.shop.cash=-100; for(Types.Pizza p:Types.Pizza.values()) b.shop.stock.put(p,0);
    for(int i=0;i<1440;i++) b.step();
    int stock=0; for(Types.Pizza p:Types.Pizza.values()) stock+=b.shop.stock.get(p);
    ok(stock>0,"still locked, stock="+stock);
    System.out.println("PASS stability");
  }
}
