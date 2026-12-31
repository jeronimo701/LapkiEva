// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/** Explicit official HTTPS release transfer. Private cache, bounded bytes, cert verified before OS handoff. */
internal object ComponentReleaseDownload {
    data class Verified(val release:ComponentReleasePolicy.Release,val file:File,val hash:String,val code:Long)
    private fun hex(bytes:ByteArray)=bytes.joinToString(""){"%02x".format(it.toInt() and 255)}
    private fun connection(url:String)= (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects=false;connectTimeout=12_000;readTimeout=15_000
        setRequestProperty("User-Agent","LapkiEva-Android");setRequestProperty("Accept-Encoding","identity")
        useCaches=false
    }
    internal class ReleaseFailure(message:String):IOException(message)
    private fun fail(message:String):Nothing=throw ReleaseFailure(message)
    private fun check(stop:AtomicBoolean){if(stop.get())fail("Загрузка отменена")}
    fun latest(component:ComponentReleasePolicy.Component,stop:AtomicBoolean):ComponentReleasePolicy.Release {
        check(stop)
        val c=connection(component.api())
        try{
            c.setRequestProperty("Accept","application/vnd.github+json")
            if(c.responseCode!=200)fail("GitHub не подтвердил актуальный релиз (HTTP "+c.responseCode+").")
            val out=java.io.ByteArrayOutputStream()
            c.inputStream.use{stream->
                val buffer=ByteArray(4096)
                while(true){check(stop);val n=stream.read(buffer);if(n<0)break;if(out.size()+n>262_144)fail("Слишком большой ответ GitHub.");out.write(buffer,0,n)}
            }
            val json=JSONObject(out.toString("UTF-8"))
            if(json.opt("draft") !is Boolean || json.opt("prerelease") !is Boolean)fail("Не подтверждён тип релиза.")
            val arr=json.getJSONArray("assets")
            if(arr.length()>100)fail("Слишком много файлов релиза.")
            val assets=(0 until arr.length()).map{index->
                val item=arr.getJSONObject(index)
                val digest=if(item.isNull("digest")||!item.has("digest"))null else item.getString("digest")
                ComponentReleasePolicy.Asset(item.getString("name"),item.getString("state"),item.getString("browser_download_url"),item.getLong("size"),digest)
            }
            return ComponentReleasePolicy.resolve(component,json.getString("tag_name"),json.getBoolean("draft"),json.getBoolean("prerelease"),assets)
                ?:fail("Не найден единственный подтверждённый APK актуального релиза.")
        }finally{c.disconnect()}
    }
    private fun signedHash(info:PackageInfo):Pair<String?,Int>{
        val signers=info.signingInfo?.apkContentsSigners?:return null to 0
        return signers.firstOrNull()?.let{hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))} to signers.size
    }
    fun verify(context:Context,release:ComponentReleasePolicy.Release,file:File,hash:String):Verified {
        if(file.length()!=release.size()||!ComponentReleasePolicy.digestMatches(release.digest(),hash))fail("Размер или SHA-256 не совпадает с релизом.")
        val pm=context.packageManager
        val info=pm.getPackageArchiveInfo(file.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES)?:fail("Android не распознал APK.")
        val (signer,count)=signedHash(info)
        if(!ComponentReleasePolicy.identity(info.packageName,info.versionName,signer,count,release))fail("Имя пакета, версия или подпись APK не совпадает.")
        val present=try{pm.getPackageInfo(release.component().pkg,PackageManager.GET_SIGNING_CERTIFICATES)}catch(_:PackageManager.NameNotFoundException){null}
        if(present!=null){
            val (presentSigner,presentCount)=signedHash(present)
            if(presentCount!=1||presentSigner!=TranslatorBridgePolicy.CERT_SHA256)fail("Установленное приложение подписано другим ключом. Оно не будет изменено.")
            if(!ComponentReleasePolicy.sameOrNewer(present.longVersionCode,info.longVersionCode))fail("Скачанный APK старее установленной версии. Понижение не выполняется.")
        }
        if(info.longVersionCode<=0)fail("Некорректная версия APK.")
        return Verified(release,file,hash,info.longVersionCode)
    }
    fun reverify(context:Context,value:Verified):Verified {
        val digest=MessageDigest.getInstance("SHA-256")
        value.file.inputStream().use{stream->val buffer=ByteArray(64*1024);var bytes=0L;while(true){val n=stream.read(buffer);if(n<0)break;bytes+=n;if(bytes>value.release.size())fail("APK изменился.");digest.update(buffer,0,n)}}
        val hash=hex(digest.digest())
        if(hash!=value.hash)fail("APK изменился после проверки.")
        return verify(context,value.release,value.file,hash)
    }
    fun download(context:Context,release:ComponentReleasePolicy.Release,stop:AtomicBoolean,progress:(Long,Long)->Unit):Verified {
        val dir=File(context.cacheDir,"verified-components");if(!dir.exists()&&!dir.mkdirs())fail("Нет папки загрузки.")
        if(dir.usableSpace<release.size()+16L*1024*1024)fail("Недостаточно свободной памяти.")
        val file=File.createTempFile(release.component().repo+"-", ".apk",dir)
        var url=release.url();var completed=false
        val digest=MessageDigest.getInstance("SHA-256")
        try{
            for(attempt in 0..4){
                check(stop)
                if(!ComponentReleasePolicy.deliveryUri(url,release))fail("Неподтверждённый адрес загрузки.")
                val c=connection(url)
                try{
                    when(val code=c.responseCode){
                        301,302,303,307,308->{
                            val location=c.getHeaderField("Location")?:fail("Некорректное перенаправление.")
                            url=URL(URL(url),location).toString()
                            if(!ComponentReleasePolicy.deliveryUri(url,release))fail("GitHub перенаправил на неподтверждённый адрес.")
                            continue
                        }
                        200->{
                            val declared=c.contentLengthLong
                            if(declared>=0&&declared!=release.size())fail("Размер ответа не совпадает с релизом.")
                            var bytes=0L
                            c.inputStream.use{input->file.outputStream().use{output->
                                val buffer=ByteArray(64*1024)
                                var last=0L
                                while(true){
                                    check(stop);val n=input.read(buffer);if(n<0)break
                                    bytes+=n;if(bytes>release.size()||bytes>ComponentReleasePolicy.MAX_APK)fail("Превышен размер APK.")
                                    output.write(buffer,0,n);digest.update(buffer,0,n)
                                    val now=android.os.SystemClock.elapsedRealtime()
                                    if(now-last>=150||bytes==release.size()){last=now;progress(bytes,release.size())}
                                }
                            }}
                            check(stop)
                            if(bytes!=release.size())fail("Загрузка неполная.")
                            val result=verify(context,release,file,hex(digest.digest()))
                            check(stop);completed=true;return result
                        }
                        else->fail("Не удалось скачать APK (HTTP "+code+").")
                    }
                }finally{c.disconnect()}
            }
            fail("Слишком много перенаправлений.")
        }finally{if(!completed)file.delete()}
    }
}
