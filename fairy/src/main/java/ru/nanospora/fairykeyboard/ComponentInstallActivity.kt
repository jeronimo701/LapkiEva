// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.product.ui.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** User-initiated, official APK download and ordinary Android installer. Never silently installs. */
internal class ComponentInstallActivity : ComponentActivity() {
    private lateinit var component:ComponentReleasePolicy.Component
    private var working by mutableStateOf(false)
    private var message by mutableStateOf("Скачивание начнётся только после нажатия кнопки.")
    private var bytes by mutableLongStateOf(-1L)
    private var total by mutableLongStateOf(-1L)
    private var verified by mutableStateOf<ComponentReleaseDownload.Verified?>(null)
    private var installed by mutableStateOf<String?>(null)
    private var correctInstalled by mutableStateOf(false)
    private var sourceAllowed by mutableStateOf(false)
    private var installedCode=0L
    private var stop:AtomicBoolean?=null
    private var handoff=false

    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        component=when(intent.getStringExtra("component")){
            ComponentReleasePolicy.Component.BAG.name->ComponentReleasePolicy.Component.BAG
            ComponentReleasePolicy.Component.TRANSLATOR.name->ComponentReleasePolicy.Component.TRANSLATOR
            else->{finish();return}
        }
        setContent { ProductTheme { Content() } }
    }
    private fun label()=if(component==ComponentReleasePolicy.Component.BAG)"Мешочек Евы" else "Переводчик Евы"
    override fun onResume(){
        super.onResume()
        if(!::component.isInitialized)return
        sourceAllowed=packageManager.canRequestPackageInstalls()
        refreshInstalled()
        val current=verified
        if(handoff){
            handoff=false
            if(current!=null&&correctInstalled&&installedCode>=current.code){
                message="Android подтвердил установленную версию. Можно открыть компонент или вернуться к настройкам."
            }else message="Установка не подтверждена. APK проверен; можно повторить системное подтверждение."
        }
    }
    private fun refreshInstalled(){
        val info=runCatching{packageManager.getPackageInfo(component.pkg,PackageManager.GET_SIGNING_CERTIFICATES)}.getOrNull()
        val pin=TranslatorBridgePolicy.CERT_SHA256.chunked(2).map{it.toInt(16).toByte()}.toByteArray()
        correctInstalled=info!=null&&info.signingInfo?.apkContentsSigners?.size==1&&
            packageManager.hasSigningCertificate(component.pkg,pin,PackageManager.CERT_INPUT_SHA256)
        installed=info?.versionName
        installedCode=info?.longVersionCode?:0L
    }
    private fun startDownload(){
        if(working||handoff)return
        if(installed!=null&&!correctInstalled){message="Установлено приложение с другой подписью. Ничего не изменено.";return}
        verified?.file?.delete();verified=null
        bytes=-1L;total=-1L;working=true;message="Проверяем последний официальный релиз GitHub…"
        val token=AtomicBoolean(false);stop=token
        Thread({
            var result:ComponentReleaseDownload.Verified?=null
            var error:String?=null
            try{
                // Remove only old temporary files from this private, dedicated cache directory.
                val dir=File(cacheDir,"verified-components")
                dir.listFiles()?.filter{it.isFile&&it.name.endsWith(".apk")&&System.currentTimeMillis()-it.lastModified()>24L*60*60*1000}
                    ?.forEach{it.delete()}
                val release=ComponentReleaseDownload.latest(component,token)
                runOnUiThread{if(!isDestroyed&&!token.get()){total=release.size();bytes=0L;message="Скачиваем "+release.version()+"…"}}
                result=ComponentReleaseDownload.download(applicationContext,release,token){done,all->
                    runOnUiThread{if(!isDestroyed&&!token.get()){bytes=done;total=all;message=if(done==all)"Проверяем APK и подпись…" else "Скачиваем APK…"}}
                }
            }catch(e:Exception){error=if(e is ComponentReleaseDownload.ReleaseFailure)e.message else "Не удалось подтвердить загрузку. Проверьте сеть и попробуйте снова."}
            val done=result
            runOnUiThread {
                if(isDestroyed||token.get()){done?.file?.delete();if(!isDestroyed){working=false;stop=null;message="Загрузка отменена."};return@runOnUiThread}
                working=false;stop=null;verified=done
                message=if(done!=null) {
                    "APK "+done.release.version()+" проверен: пакет, версия, подпись." +
                    (if(done.release.digest()!=null)" SHA-256 совпадает с GitHub." else " GitHub не сообщил SHA-256; проверена подпись APK.") +
                    " Установка — только через подтверждение Android."
                } else error?:"Загрузка не подтверждена."
            }
        },"EvaComponentDownload").start()
    }
    private fun authorizeInstall(){
        if(working||verified==null)return
        try{
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+packageName)))
            message="Разрешите установку из Лапок Евы в Android, вернитесь и нажмите «Установить»."
        }catch(_:RuntimeException){message="Не удалось открыть системное разрешение. APK не установлен."}
    }
    private fun install(){
        val current=verified?:return
        if(working||handoff)return
        if(!packageManager.canRequestPackageInstalls()){authorizeInstall();return}
        working=true;message="Повторно проверяем файл перед передачей Android…"
        Thread({
            val checked=runCatching{ComponentReleaseDownload.reverify(applicationContext,current)}
            runOnUiThread{
                if(isDestroyed)return@runOnUiThread
                working=false
                if(checked.isFailure){message=(checked.exceptionOrNull() as? ComponentReleaseDownload.ReleaseFailure)?.message?:"APK не подтверждён.";verified=null;current.file.delete();return@runOnUiThread}
                if(!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){message="Вернитесь в окно и нажмите «Установить».";return@runOnUiThread}
                try{
                    val uri=FileProvider.getUriForFile(this,packageName+".verified-component-apk",current.file)
                    val install=Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    install.clipData=ClipData.newRawUri("Проверенный APK",uri)
                    handoff=true
                    startActivity(install)
                }catch(_:Exception){handoff=false;message="Системный установщик не открылся. APK не был установлен."}
            }
        },"EvaComponentVerify").start()
    }
    private fun openInstalled(){
        refreshInstalled()
        if(!correctInstalled){message="Подпись установленного компонента не подтверждена.";return}
        val launch=packageManager.getLaunchIntentForPackage(component.pkg)
        if(launch?.component?.packageName!=component.pkg){message="Не удалось открыть компонент.";return}
        runCatching{startActivity(launch)}.onFailure{message="Не удалось открыть компонент."}
    }
    @Composable private fun Content(){
        ProductScaffold(title=label(),onBack={finish()}){padding->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)){
                SettingsSection(title="Официальный APK"){
                    SettingsInfoRow(title=label(),summary="Источник: GitHub · jeronimo701/"+component.repo+
                        (installed?.let{"\nУстановлено: "+it}.orEmpty()))
                    SettingsInfoRow(title=message)
                    if(working){
                        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            if(total>0&&bytes>=0&&bytes<total){
                                val percent=(bytes.toDouble()/total).coerceIn(0.0,1.0).toFloat()
                                LinearProgressIndicator(progress={percent},modifier=Modifier.fillMaxWidth())
                                Text("${(percent*100).toInt()}% · ${bytes/1_000_000} / ${total/1_000_000} МБ")
                            }else LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
                        }
                        if(stop!=null)SettingsOperationButton(title="Отменить",outlined=true,onClick={stop?.set(true);message="Отменяем загрузку…"})
                    }else{
                        SettingsOperationButton(title=if(verified==null)"Проверить и скачать" else "Скачать заново",outlined=verified!=null,
                            enabled=installed==null||correctInstalled,disabledReason="Другая подпись, обновление заблокировано",onClick=::startDownload)
                        val file=verified
                        if(file!=null){
                            SettingsInfoRow(title="Проверенный APK "+file.release.version(),summary="SHA-256: "+file.hash)
                            if(!sourceAllowed)SettingsOperationButton(title="Разрешить установку APK",summary="Android откроет разрешение для Лапок Евы. Затем вернитесь сюда.",onClick=::authorizeInstall)
                            else SettingsOperationButton(title="Установить",summary="Android попросит подтвердить установку. Тихой установки нет.",onClick=::install)
                        }
                        if(correctInstalled)SettingsOperationButton(title="Открыть "+label(),outlined=true,onClick=::openInstalled)
                    }
                }
                SettingsSection(title="Настройка"){
                    SettingsInfoRow(title="После установки",summary="Вернитесь в Лапки: Модели и диктовка → Переводчик. Выберите компонент, скачайте русский языковой пакет вручную. Скачивание APK не скачивает языковые пакеты.")
                    SettingsOperationButton(title="Вернуться в Лапки",outlined=true,onClick={finish()})
                }
            }
        }
    }
    override fun onDestroy(){stop?.set(true);if(!handoff)verified?.file?.delete();super.onDestroy()}
    companion object {
        fun open(context:Context,component:ComponentReleasePolicy.Component){
            context.startActivity(Intent(context,ComponentInstallActivity::class.java).putExtra("component",component.name)
                .addFlags(if(context is android.app.Activity)0 else Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
