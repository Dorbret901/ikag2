import com.underworld.mod.core.CityInstaller;
import java.nio.file.*;
public class CityInstallerTest {
  static void ok(boolean c,String m){ if(!c) throw new AssertionError(m); }
  static long count(Path d) throws Exception { if(!Files.isDirectory(d)) return 0; try(var s=Files.list(d)){ return s.filter(f->f.toString().endsWith(".mca")).count(); } }
  public static void main(String[] a) throws Exception {
    Path map=Path.of(a[0]), tmp=Files.createTempDirectory("uw");
    Path city=tmp.resolve("city"), w1=tmp.resolve("world1"), w2=tmp.resolve("world2"), old=tmp.resolve("old");
    ok(CityInstaller.install(w1,city,null)==CityInstaller.Result.NO_TEMPLATE,"missing map reported");
    // the void world writes empty-city region files before the player adds the map
    Files.createDirectories(w1.resolve("region")); Files.write(w1.resolve("region/r.-1.-1.mca"),new byte[]{1});
    Files.createDirectories(city); Files.createSymbolicLink(city.resolve("Midtown"),map);
    ok(CityInstaller.install(w1,city,null)==CityInstaller.Result.INSTALLED,"retry after adding map");
    for(String f:new String[]{"region","entities","poi"}) ok(count(w1.resolve(f))==count(map.resolve(f)),f+" count");
    ok(Files.mismatch(w1.resolve("region/r.-1.-1.mca"),map.resolve("region/r.-1.-1.mca"))==-1,"identical");
    Files.write(w1.resolve("region/r.-1.-1.mca"),new byte[]{7});
    ok(CityInstaller.install(w1,city,null)==CityInstaller.Result.ALREADY&&Files.size(w1.resolve("region/r.-1.-1.mca"))==1,"player changes kept");
    ok(CityInstaller.install(w2,city,null)==CityInstaller.Result.INSTALLED,"second world");
    ok(Files.size(w1.resolve("region/r.-1.-1.mca"))==1,"worlds are separate");
    Files.createDirectories(old.resolve("region")); Files.write(old.resolve("region/r.0.0.mca"),new byte[]{5});
    ok(CityInstaller.install(old,city,null)==CityInstaller.Result.NOT_EMPTY&&Files.size(old.resolve("region/r.0.0.mca"))==1,"existing world untouched");
    if(a.length>1) try(var jar=FileSystems.newFileSystem(Path.of(a[1]))){ // template bundled inside a JAR
      Path w3=tmp.resolve("world3"), bundled=jar.getPath("underworld_city");
      ok(CityInstaller.install(w3,tmp.resolve("nothing"),bundled)==CityInstaller.Result.INSTALLED,"install from jar");
      for(String f:new String[]{"region","entities","poi"}) ok(count(w3.resolve(f))==count(map.resolve(f)),"jar "+f);
      try(var s=Files.list(map.resolve("region"))){ for(Path p:(Iterable<Path>)s::iterator) ok(Files.mismatch(p,w3.resolve("region").resolve(p.getFileName()))==-1,"jar bytes "+p.getFileName()); }
      System.out.println("PASS install from packed JAR");
    }
    // a ZIP extracted as is: two folders above region/
    Path real=tmp.resolve("real/outer/inner/region"); Files.createDirectories(real); Files.write(real.resolve("r.0.0.mca"),new byte[]{1});
    ok(CityInstaller.findTemplate(tmp.resolve("real"))!=null,"nested folders");
    System.out.println("PASS installer: "+count(w2.resolve("region"))+" region files");
  }
}
