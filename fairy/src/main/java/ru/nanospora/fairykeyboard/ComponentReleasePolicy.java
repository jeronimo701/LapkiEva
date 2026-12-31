// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.net.URI;
import java.util.List;
import java.util.Set;

/** Only two fixed developer release repositories. No arbitrary APK URL or redirect. */
final class ComponentReleasePolicy {
 static final long MAX_APK=256L*1024*1024;
 enum Component {
  BAG("EvaBag","ru.nanospora.evabag","",".apk"),
  TRANSLATOR("EvaTranslator","ru.nanospora.evatranslator","","-arm64.apk");
  final String repo,pkg,prefix,suffix;
  Component(String repo,String pkg,String prefix,String suffix){this.repo=repo;this.pkg=pkg;this.prefix=prefix;this.suffix=suffix;}
  String api(){return "https://api.github.com/repos/jeronimo701/"+repo+"/releases/latest";}
  String page(){return "https://github.com/jeronimo701/"+repo+"/releases/latest";}
 }
 record Asset(String name,String state,String url,long size,String digest){}
 record Release(Component component,String tag,String version,String url,long size,String digest){}
 static Release resolve(Component component,String tag,boolean draft,boolean pre,List<Asset> assets){
  if(component==null||draft||pre||tag==null||!tag.matches("v[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")||assets==null||assets.size()>100)return null;
  String version=tag.substring(1),name=component.repo+"-"+version+component.suffix;
  String expected="https://github.com/jeronimo701/"+component.repo+"/releases/download/"+tag+"/"+name;
  Asset found=null;
  for(Asset a:assets)if(a!=null&&name.equals(a.name())){if(found!=null)return null;found=a;}
  if(found==null||!"uploaded".equals(found.state())||!expected.equals(found.url())||found.size()<=0||found.size()>MAX_APK)return null;
  String hash=found.digest();
  if(hash!=null&&!hash.isEmpty()&&!hash.matches("sha256:[a-fA-F0-9]{64}"))return null;
  return new Release(component,tag,version,expected,found.size(),hash==null||hash.isEmpty()?null:hash.substring(7).toLowerCase(java.util.Locale.ROOT));
 }
 static boolean deliveryUri(String url,Release release){
  if(url==null||release==null)return false;
  try{
   URI u=new URI(url);
   if(!"https".equals(u.getScheme())||u.getRawUserInfo()!=null||u.getFragment()!=null||u.getHost()==null||(u.getPort()!=-1&&u.getPort()!=443))return false;
   if("github.com".equals(u.getHost()))return url.equals(release.url());
   return Set.of("release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com").contains(u.getHost());
  }catch(Exception e){return false;}
 }
 static boolean identity(String packageName,String version,String signer,int count,Release release){
  return release!=null&&release.component().pkg.equals(packageName)&&release.version().equals(version)&&count==1&&TranslatorBridgePolicy.CERT_SHA256.equals(signer);
 }
 static boolean digestMatches(String expected,String actual){return actual!=null&&actual.matches("[a-f0-9]{64}")&&(expected==null||expected.equals(actual));}
 static boolean sameOrNewer(long current,long candidate){return candidate>0&&candidate>=current;}
 private ComponentReleasePolicy(){}
}
