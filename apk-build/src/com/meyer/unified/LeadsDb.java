package com.meyer.unified;
import android.content.*; import android.database.*; import android.database.sqlite.*;
import org.json.*; import java.io.*; import java.util.*; import java.util.zip.*;
import javax.xml.parsers.*; import org.w3c.dom.*;
public class LeadsDb extends SQLiteOpenHelper{
 LeadsDb(Context c){super(c,"meyer_leads.db",null,1);}
 public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE leads(number TEXT,name TEXT,tier TEXT,area TEXT,project TEXT,PRIMARY KEY(number,tier))");
  d.execSQL("CREATE INDEX i_tier ON leads(tier)");d.execSQL("CREATE INDEX i_name ON leads(name)");}
 public void onUpgrade(SQLiteDatabase d,int a,int b){}
 static String digits(String s){if(s==null)return "";String n=s.replaceAll("[^0-9]","");
  if(n.startsWith("0020"))n=n.substring(2); if(n.startsWith("0")&&n.length()==11)n="20"+n.substring(1); return n;}
 // Parse xlsx (zip+xml) - sheets are tiers (درجة أولى..) + categories; master has الدرجة column
 public JSONObject importXlsx(InputStream in) throws Exception{
  ZipInputStream z=new ZipInputStream(in); Map<String,byte[]> files=new HashMap<>(); ZipEntry e;
  while((e=z.getNextEntry())!=null){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[8192];int r;
   while((r=z.read(b))>0)o.write(b,0,r); files.put(e.getName(),o.toByteArray());}
  List<String> shared=new ArrayList<>();
  if(files.containsKey("xl/sharedStrings.xml")){
   Document d=parse(files.get("xl/sharedStrings.xml"));NodeList si=d.getElementsByTagName("si");
   for(int i=0;i<si.getLength();i++)shared.add(si.item(i).getTextContent());}
  // sheet name -> file via workbook + rels
  Document wb=parse(files.get("xl/workbook.xml"));
  Map<String,String> rels=new HashMap<>();
  if(files.containsKey("xl/_rels/workbook.xml.rels")){Document rd=parse(files.get("xl/_rels/workbook.xml.rels"));
   NodeList rn=rd.getElementsByTagName("Relationship");
   for(int i=0;i<rn.getLength();i++){Element el=(Element)rn.item(i);rels.put(el.getAttribute("Id"),el.getAttribute("Target"));}}
  SQLiteDatabase db=getWritableDatabase();db.beginTransaction();int total=0;JSONObject per=new JSONObject();
  try{db.delete("leads",null,null);
   NodeList sheets=wb.getElementsByTagName("sheet");
   for(int s=0;s<sheets.getLength();s++){Element sh=(Element)sheets.item(s);
    String name=sh.getAttribute("name"); if(name.equals("ملخص"))continue;
    String rid=sh.getAttribute("r:id"); String target=rels.get(rid);
    if(target==null)continue; if(!target.startsWith("xl/"))target="xl/"+target.replace("../","");
    byte[] data=files.get(target); if(data==null)continue;
    Document sd=parse(data);NodeList rows=sd.getElementsByTagName("row");
    Map<String,Integer> col=new HashMap<>();int cnt=0;
    for(int r=0;r<rows.getLength();r++){NodeList cells=((Element)rows.item(r)).getElementsByTagName("c");
     List<String> vals=new ArrayList<>();
     for(int ci=0;ci<cells.getLength();ci++){Element cell=(Element)cells.item(ci);
      String ref=cell.getAttribute("r").replaceAll("[0-9]","");int idx=colIdx(ref);
      while(vals.size()<=idx)vals.add("");
      String t=cell.getAttribute("t");String v="";
      NodeList vs=cell.getElementsByTagName("v");NodeList iss=cell.getElementsByTagName("is");
      if(vs.getLength()>0)v=vs.item(0).getTextContent();
      else if(iss.getLength()>0)v=iss.item(0).getTextContent();
      if("s".equals(t)&&!v.isEmpty()){try{v=shared.get(Integer.parseInt(v));}catch(Exception ex){}}
      vals.set(idx,v);}
     if(r==0){for(int i=0;i<vals.size();i++)col.put(vals.get(i).trim(),i);continue;}
     String nm=get(vals,col,"الاسم");String ph=get(vals,col,"التليفونات");
     if(ph.isEmpty())ph=get(vals,col,"التليفون");
     String tier=get(vals,col,"الدرجة"); if(tier.isEmpty())tier=name;
     String area=get(vals,col,"المناطق"),proj=get(vals,col,"المشروعات");
     for(String one:ph.split("[,;/\\s]+")){String num=digits(one);
      if(num.length()<10)continue;
      ContentValues cv=new ContentValues();cv.put("number",num);cv.put("name",nm);
      cv.put("tier",tier);cv.put("area",area);cv.put("project",proj);
      if(db.insertWithOnConflict("leads",null,cv,SQLiteDatabase.CONFLICT_IGNORE)>0){cnt++;total++;}}
    }
    per.put(name,cnt);}
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}
  JSONObject o=new JSONObject();o.put("total",total);o.put("sheets",per);return o;
 }
 static int colIdx(String ref){int n=0;for(char ch:ref.toCharArray())n=n*26+(ch-'A'+1);return n-1;}
 static String get(List<String> v,Map<String,Integer> c,String k){Integer i=c.get(k);
  return i!=null&&i<v.size()?v.get(i).trim():"";}
 static Document parse(byte[] b)throws Exception{DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();
  f.setNamespaceAware(false);return f.newDocumentBuilder().parse(new ByteArrayInputStream(b));}
 public JSONArray tiers(){JSONArray a=new JSONArray();
  Cursor c=getReadableDatabase().rawQuery("SELECT tier,COUNT(*) FROM leads GROUP BY tier ORDER BY COUNT(*) DESC",null);
  while(c.moveToNext()){try{JSONObject o=new JSONObject();o.put("tier",c.getString(0));o.put("count",c.getInt(1));a.put(o);}catch(Exception e){}}
  c.close();return a;}
 public JSONArray query(String tier,String search,int limit,int offset){JSONArray a=new JSONArray();
  StringBuilder q=new StringBuilder("SELECT number,name,tier,area,project FROM leads WHERE 1=1");
  List<String> args=new ArrayList<>();
  if(tier!=null&&!tier.isEmpty()){q.append(" AND tier=?");args.add(tier);}
  if(search!=null&&!search.isEmpty()){q.append(" AND (name LIKE ? OR number LIKE ? OR area LIKE ? OR project LIKE ?)");
   String s="%"+search+"%";args.add(s);args.add(s);args.add(s);args.add(s);}
  q.append(" ORDER BY tier,name LIMIT ? OFFSET ?");args.add(""+limit);args.add(""+offset);
  Cursor c=getReadableDatabase().rawQuery(q.toString(),args.toArray(new String[0]));
  while(c.moveToNext()){try{JSONObject o=new JSONObject();o.put("number",c.getString(0));o.put("name",c.getString(1));
   o.put("tier",c.getString(2));o.put("area",c.getString(3));o.put("project",c.getString(4));a.put(o);}catch(Exception e){}}
  c.close();return a;}
 public JSONArray queryUnsent(String tier,int limit,java.util.Set<String> sent){
  JSONArray out=new JSONArray();int offset=0;
  while(out.length()<limit){
   JSONArray page=query(tier,"",500,offset); if(page.length()==0)break;
   for(int i=0;i<page.length()&&out.length()<limit;i++){
    try{JSONObject o=page.getJSONObject(i);
     if(sent==null||!sent.contains(o.optString("number")))out.put(o);}catch(Exception e){}}
   offset+=page.length(); if(page.length()<500)break;}
  return out;}
 public int total(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM leads",null);
  int n=c.moveToFirst()?c.getInt(0):0;c.close();return n;}
}
