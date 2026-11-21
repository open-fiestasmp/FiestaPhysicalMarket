import com.fiesta.auction.LegacyExpansionCheck;
import java.nio.file.*;
import java.util.jar.*;
public final class LegacyExpansionCheckTest{
 static void jar(Path p,String entry)throws Exception{try(JarOutputStream out=new JarOutputStream(Files.newOutputStream(p))){out.putNextEntry(new JarEntry(entry));out.write(1);out.closeEntry();}}
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("fiesta-legacy-check");jar(dir.resolve("unrelated.jar"),"other/Plugin.class");if(LegacyExpansionCheck.present(dir))throw new AssertionError("unrelated expansion matched");
  jar(dir.resolve("renamed.JAR"),"com/fiesta/auction/AuctionBarrel.class");if(!LegacyExpansionCheck.present(dir))throw new AssertionError("legacy expansion missed");
  Files.delete(dir.resolve("renamed.JAR"));Files.writeString(dir.resolve("bad.jar"),"not a zip");try{LegacyExpansionCheck.present(dir);throw new AssertionError("corrupt jar accepted");}catch(java.io.IOException expected){}
  System.out.println("Legacy expansion checks passed: unrelated, renamed legacy, and unreadable jars.");
 }
}
