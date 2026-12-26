import com.underworld.mod.core.*;
import java.nio.file.*;
import java.util.*;
public class MapCheckTest {
  static Map<String,String> load(String f) throws Exception { Map<String,String> m=new HashMap<>();
    for(String l:Files.readAllLines(Path.of(f))){var p=l.split(" ");m.put(p[0]+" "+p[1]+" "+p[2],p[3]);} return m; }
  static MapCheck.Result run(Map<String,String> m){ return MapCheck.check((x,y,z)->m.getOrDefault(x+" "+y+" "+z,"minecraft:air")); }
  static void ok(boolean c,String s){ if(!c) throw new AssertionError(s); }
  public static void main(String[] a) throws Exception {
    var orig=load(a[0]); var pack=load(a[1]);
    var r=run(orig); ok(r.canPrepare()&&r.missing().size()==4,"original map "+r);
    var p=run(pack); ok(p.canPrepare()&&p.missing().isEmpty(),"start pack map "+p);
    var empty=run(new HashMap<>()); ok(!empty.canPrepare()&&empty.matched()==0&&empty.missing().isEmpty(),"other world");
    var edited=new HashMap<>(orig); var f=MapCheck.FINGERPRINT;
    for(int i=0;i<4;i++) edited.remove(f.get(i).x()+" "+f.get(i).y()+" "+f.get(i).z());
    ok(run(edited).canPrepare(),"small edits tolerated");
    var blocked=new HashMap<>(orig); blocked.put("-495 -16 -296","minecraft:stone");
    var b=run(blocked); ok(b.isMidtown()&&!b.canPrepare(),"occupied cell must stop setup");
    System.out.println("PASS MapCheck: original="+r.matched()+"/"+r.total()+" pack="+p.matched()+"/"+p.total());
  }
}
