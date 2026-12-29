package com.meyer.unified;
import android.content.*; import android.database.*; import android.net.Uri; import android.os.*;
import java.io.*;
// Minimal FileProvider (no androidx in this build): serves report CSVs from cache/reports.
public class ReportProvider extends ContentProvider{
 static Uri uriFor(Context c,File f){
  return Uri.parse("content://com.meyer.unified.fileprovider/reports/"+f.getName());}
 public boolean onCreate(){return true;}
 File fileFor(Uri u){return new File(new File(getContext().getCacheDir(),"reports"),u.getLastPathSegment());}
 public Cursor query(Uri u,String[] p,String s,String[] a,String o){
  MatrixCursor c=new MatrixCursor(new String[]{"_display_name","_size"});
  File f=fileFor(u);c.addRow(new Object[]{f.getName(),f.length()});return c;}
 public String getType(Uri u){String n=u.getLastPathSegment();
  return n!=null&&n.toLowerCase().endsWith(".pdf")?"application/pdf":"text/csv";}
 public Uri insert(Uri u,ContentValues v){return null;}
 public int delete(Uri u,String s,String[] a){return 0;}
 public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  return ParcelFileDescriptor.open(fileFor(u),ParcelFileDescriptor.MODE_READ_ONLY);}
}
