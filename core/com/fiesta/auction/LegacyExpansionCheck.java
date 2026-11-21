package com.fiesta.auction;
import java.io.IOException;
import java.nio.file.*;
import java.util.Locale;
import java.util.zip.ZipFile;

/** Detect old PAPI auction code even before PlaceholderAPI registers its delayed listeners. */
public final class LegacyExpansionCheck {
 private LegacyExpansionCheck(){}
 public static boolean present(Path directory)throws IOException{
  if(Files.notExists(directory))return false;
  if(!Files.isDirectory(directory))throw new IOException("Cannot inspect expansion directory");
  try(DirectoryStream<Path> files=Files.newDirectoryStream(directory)){
   for(Path file:files){
    if(!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))continue;
    try(ZipFile jar=new ZipFile(file.toFile())){if(jar.getEntry("com/fiesta/auction/AuctionBarrel.class")!=null)return true;}
   }
  }
  return false;
 }
}
