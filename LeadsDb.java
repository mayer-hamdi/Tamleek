package com.meyer.unified;
import android.content.*; import android.database.*; import android.database.sqlite.*;
import org.json.*; import java.io.*; import java.util.*; import java.util.zip.*;
import javax.xml.parsers.*; import org.w3c.dom.*;
public class LeadsDb extends SQLiteOpenHelper{
 Context ctx;
 LeadsDb(Context c){super(c,"meyer_leads.db",null,1);ctx=c;}
 // Never let a read create an empty DB file: while the bundled DB is
 // still being copied, opening the helper would create a plain empty
 // leads table that then shadows/conflicts with the seeded file.
 boolean dbFileReady(){try{java.io.File f=ctx.getDatabasePath("meyer_leads.db");
  return f.exists()&&f.length()>1000000;}catch(Exception e){return false;}}
 public void onCreate(SQLiteDatabase d){
  // IF NOT EXISTS: the bundled DB ships prebuilt tables/view; if its
  // user_version is ever 0 the helper calls onCreate on a full DB and
  // a plain CREATE TABLE throws, making every later open throw too
  // (the stuck "الداتا بتجهز" bug in v4.44/v4.45).
  try{d.execSQL("CREATE TABLE IF NOT EXISTS leads(number TEXT,name TEXT,tier TEXT,area TEXT,project TEXT,PRIMARY KEY(number,tier))");}catch(Exception ignored){}
  try{d.execSQL("CREATE INDEX IF NOT EXISTS i_tier ON leads(tier)");}catch(Exception ignored){}
  try{d.execSQL("CREATE INDEX IF NOT EXISTS i_name ON leads(name)");}catch(Exception ignored){}}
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
  SQLiteDatabase db=getWritableDatabase();
  // v5 compact DB exposes leads as a view; importing a file replaces it
  // with a plain table again.
  Cursor vc=db.rawQuery("SELECT type FROM sqlite_master WHERE name='leads'",null);
  boolean isView=vc.moveToFirst()&&"view".equals(vc.getString(0));vc.close();
  if(isView){db.execSQL("DROP VIEW leads");db.execSQL("DROP TABLE IF EXISTS leads_compact");
   db.execSQL("DROP TABLE IF EXISTS names");db.execSQL("DROP TABLE IF EXISTS areas");
   db.execSQL("DROP TABLE IF EXISTS projects");db.execSQL("DROP TABLE IF EXISTS tiers");
   db.execSQL("DROP TABLE IF EXISTS tier_order");
   db.execSQL("CREATE TABLE leads(number TEXT,name TEXT,tier TEXT,area TEXT,project TEXT,PRIMARY KEY(number,tier))");
   db.execSQL("CREATE INDEX i_tier ON leads(tier,name,number)");db.execSQL("CREATE INDEX i_name ON leads(name)");}
  db.beginTransaction();int total=0;JSONObject per=new JSONObject();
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
  tiersCache=null;JSONObject o=new JSONObject();o.put("total",total);o.put("sheets",per);return o;
 }
 static int colIdx(String ref){int n=0;for(char ch:ref.toCharArray())n=n*26+(ch-'A'+1);return n-1;}
 static String get(List<String> v,Map<String,Integer> c,String k){Integer i=c.get(k);
  return i!=null&&i<v.size()?v.get(i).trim():"";}
 static Document parse(byte[] b)throws Exception{DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();
  f.setNamespaceAware(false);return f.newDocumentBuilder().parse(new ByteArrayInputStream(b));}
 static JSONArray tiersCache=null;
 public void ensureTierCounts(){
  if(!dbFileReady())return;
  try{SQLiteDatabase db=getWritableDatabase();
   Cursor c=db.rawQuery("PRAGMA table_info(tier_order)",null);boolean hasCnt=false,hasTable=false;
   while(c.moveToNext()){hasTable=true;if("cnt".equals(c.getString(1)))hasCnt=true;}c.close();
   if(!hasTable){db.execSQL("CREATE TABLE tier_order(tier TEXT PRIMARY KEY,ord INTEGER,cnt INTEGER)");}
   else if(!hasCnt){db.execSQL("ALTER TABLE tier_order ADD COLUMN cnt INTEGER");}
   c=db.rawQuery("SELECT COUNT(*) FROM tier_order WHERE cnt IS NULL OR cnt=0",null);
   int missing=c.moveToFirst()?c.getInt(0):1;c.close();
   c=db.rawQuery("SELECT COUNT(*) FROM tier_order",null);int rows=c.moveToFirst()?c.getInt(0):0;c.close();
   if(rows==0||missing>0){
    db.execSQL("DELETE FROM tier_order");
    db.execSQL("INSERT INTO tier_order(tier,ord,cnt) SELECT t.tier,t.id,COUNT(*) FROM leads_compact l JOIN tiers t ON t.id=l.tier_id GROUP BY t.id");}
   try{db.execSQL("CREATE INDEX IF NOT EXISTS i_lc_project ON leads_compact(project_id,number)");}catch(Exception ignored){}
   try{db.execSQL("CREATE INDEX IF NOT EXISTS i_lc_area ON leads_compact(area_id,number)");}catch(Exception ignored){}
   tiersCache=null;
  }catch(Exception ignored){}}
 public JSONArray tiers(){if(tiersCache!=null)return tiersCache;if(!dbFileReady())return new JSONArray();
  JSONArray a=new JSONArray();Cursor c=null;
  try{c=getReadableDatabase().rawQuery("SELECT tier,cnt FROM tier_order WHERE cnt>0 ORDER BY ord",null);
   if(!c.moveToFirst()){c.close();c=null;}}
  catch(Exception e){if(c!=null)c.close();c=null;}
  if(c==null){try{c=getReadableDatabase().rawQuery("SELECT t.tier,COUNT(*) FROM leads_compact l JOIN tiers t ON t.id=l.tier_id GROUP BY t.tier ORDER BY t.id",null);}
   catch(Exception e){c=getReadableDatabase().rawQuery("SELECT tier,COUNT(*) FROM leads GROUP BY tier ORDER BY COUNT(*) DESC",null);}}
  else c.moveToPosition(-1);
  while(c.moveToNext()){try{JSONObject o=new JSONObject();o.put("tier",c.getString(0));o.put("count",c.getInt(1));a.put(o);}catch(Exception e){}}
  c.close();if(a.length()>0)tiersCache=a;return a;}
 boolean compact(){if(!dbFileReady())return false;try{Cursor c=getReadableDatabase().rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='leads_compact'",null);
  boolean r=c.moveToFirst();c.close();return r;}catch(Exception e){return false;}}
 public JSONObject compoundSearch(String q){JSONObject o=new JSONObject();int n=0;
  try{if(q!=null&&q.trim().length()>=2&&compact()){
   String like="%"+q.trim()+"%";
   Cursor c=getReadableDatabase().rawQuery(
    "SELECT COUNT(DISTINCT number) FROM leads_compact WHERE "+
    "tier_id IN (SELECT id FROM tiers WHERE tier LIKE ?) OR "+
    "area_id IN (SELECT id FROM areas WHERE area LIKE ?) OR "+
    "project_id IN (SELECT id FROM projects WHERE project LIKE ?)",new String[]{like,like,like});
   if(c.moveToFirst())n=c.getInt(0);c.close();}}catch(Exception ignored){}
  try{o.put("count",n);o.put("q",q==null?"":q.trim());}catch(Exception ignored){}return o;}
 public JSONArray query(String tier,String search,int limit,int offset){JSONArray a=new JSONArray();if(!dbFileReady())return a;
  if(compact()){
   StringBuilder q=new StringBuilder("SELECT CAST(l.number AS TEXT),n.name,t.tier,a.area,p.project FROM leads_compact l "+
    "JOIN tiers t ON t.id=l.tier_id JOIN names n ON n.id=l.name_id JOIN areas a ON a.id=l.area_id JOIN projects p ON p.id=l.project_id WHERE 1=1");
   List<String> args=new ArrayList<>();
   if(tier!=null&&!tier.isEmpty()){q.append(" AND l.tier_id=(SELECT id FROM tiers WHERE tier=?)");args.add(tier);}
   if(search!=null&&!search.isEmpty()){q.append(" AND (n.name LIKE ? OR CAST(l.number AS TEXT) LIKE ? OR a.area LIKE ? OR p.project LIKE ?)");
    String s="%"+search+"%";args.add(s);args.add(s);args.add(s);args.add(s);}
   q.append(" ORDER BY l.number LIMIT ? OFFSET ?");args.add(""+limit);args.add(""+offset);
   Cursor c=getReadableDatabase().rawQuery(q.toString(),args.toArray(new String[0]));
   while(c.moveToNext()){try{JSONObject o=new JSONObject();o.put("number",c.getString(0));o.put("name",c.getString(1));
    o.put("tier",c.getString(2));o.put("area",c.getString(3));o.put("project",c.getString(4));a.put(o);}catch(Exception e){}}
   c.close();return a;}
  StringBuilder q=new StringBuilder("SELECT number,name,tier,area,project FROM leads WHERE 1=1");
  List<String> args=new ArrayList<>();
  if(tier!=null&&!tier.isEmpty()){q.append(" AND tier=?");args.add(tier);}
  if(search!=null&&!search.isEmpty()){q.append(" AND (name LIKE ? OR number LIKE ? OR area LIKE ? OR project LIKE ?)");
   String s="%"+search+"%";args.add(s);args.add(s);args.add(s);args.add(s);}
  q.append(" ORDER BY number LIMIT ? OFFSET ?");args.add(""+limit);args.add(""+offset);
  Cursor c=getReadableDatabase().rawQuery(q.toString(),args.toArray(new String[0]));
  while(c.moveToNext()){try{JSONObject o=new JSONObject();o.put("number",c.getString(0));o.put("name",c.getString(1));
   o.put("tier",c.getString(2));o.put("area",c.getString(3));o.put("project",c.getString(4));a.put(o);}catch(Exception e){}}
  c.close();return a;}
 public JSONArray queryUnsent(String tier,int limit,java.util.Set<String> sent){
  JSONArray out=new JSONArray();int offset=0;
  while(out.length()<limit){
   JSONArray page=query(tier,"",2000,offset); if(page.length()==0)break;
   for(int i=0;i<page.length()&&out.length()<limit;i++){
    try{JSONObject o=page.getJSONObject(i);
     String rn=o.optString("number");
     if(sent==null||(!sent.contains(rn)&&!sent.contains(SenderEngine.normalizeNumber(rn))))out.put(o);}catch(Exception e){}}
   offset+=page.length(); if(page.length()<2000)break;}
  return out;}
 public JSONArray queryUnsentCompound(String q,int limit,java.util.Set<String> sent){
  JSONArray out=new JSONArray();if(!compact()||q==null||q.trim().isEmpty())return out;
  java.util.Set<String> seen=new java.util.HashSet<>();int offset=0;String like="%"+q.trim()+"%";
  while(out.length()<limit){
   Cursor c=getReadableDatabase().rawQuery(
    "SELECT CAST(l.number AS TEXT),n.name,t.tier,a.area,p.project FROM leads_compact l "+
    "JOIN tiers t ON t.id=l.tier_id JOIN names n ON n.id=l.name_id JOIN areas a ON a.id=l.area_id JOIN projects p ON p.id=l.project_id "+
    "WHERE l.tier_id IN (SELECT id FROM tiers WHERE tier LIKE ?) OR l.area_id IN (SELECT id FROM areas WHERE area LIKE ?) OR l.project_id IN (SELECT id FROM projects WHERE project LIKE ?) ORDER BY l.number LIMIT 2000 OFFSET ?",
    new String[]{like,like,like,""+offset});
   int rows=0;
   while(c.moveToNext()){rows++;String num=c.getString(0);
    if(seen.contains(num)||(sent!=null&&(sent.contains(num)||sent.contains(SenderEngine.normalizeNumber(num)))))continue;seen.add(num);
    try{JSONObject o=new JSONObject();o.put("number",num);o.put("name",c.getString(1));
     o.put("tier","بحث: "+q.trim());o.put("area",c.getString(3));o.put("project",c.getString(4));out.put(o);}catch(Exception e){}
    if(out.length()>=limit)break;}
   c.close();offset+=rows;if(rows<2000)break;}
  return out;}
 public int total(){if(!dbFileReady())return 0;Cursor c;
  try{c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM leads_compact",null);}
  catch(Exception e){c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM leads",null);}
  int n=c.moveToFirst()?c.getInt(0):0;c.close();return n;}
}
