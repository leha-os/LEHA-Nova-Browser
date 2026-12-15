/*
 * Nova LEHA Browser
 * Copyright (c) 2026 Le Ha. All rights reserved.
 */
package com.leha.nova.browser

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

object Scripts {
    private val cache = ConcurrentHashMap<String, String>()

    fun get(context: Context, name: String): String = cache.getOrPut(name) {
        context.assets.open("js/$name").bufferedReader().use { it.readText() }
    }

    fun jsString(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                ' ' -> sb.append("\\u2028")
                ' ' -> sb.append("\\u2029")
                '<' -> sb.append("\\u003c")
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

    fun injectCss(id: String, css: String): String =
        "(function(){var s=document.getElementById('$id');if(!s){s=document.createElement('style');s.id='$id';" +
            "(document.head||document.documentElement).appendChild(s);}s.textContent=${jsString(css)};})();"

    fun removeCss(id: String) = "(function(){var s=document.getElementById('$id');if(s)s.remove();})();"

    fun setSpeed(rate: Float) =
        "(function(r){window.__novaRate=r;function a(){document.querySelectorAll('video,audio').forEach(function(v){v.playbackRate=r;});}" +
            "a();if(!window.__novaRateObs){window.__novaRateObs=1;document.addEventListener('play',function(e){if(window.__novaRate&&e.target.playbackRate!==window.__novaRate)e.target.playbackRate=window.__novaRate;},true);}})($rate);"

    const val PAUSE_MEDIA = "document.querySelectorAll('video,audio').forEach(function(v){v.pause();});"
    const val IS_PLAYING =
        "(function(){var p=false;document.querySelectorAll('video,audio').forEach(function(v){if(!v.paused&&!v.ended)p=true;});return p;})();"
    const val PAGE_TEXT =
        "(function(){var t=document.body?document.body.innerText:'';return JSON.stringify({title:document.title,url:location.href,lang:document.documentElement.lang||'',text:t.substring(0,60000)});})();"
    const val SELECTION = "(function(){return String(window.getSelection?window.getSelection():'');})();"
    const val IMAGES =
        "(function(){var s={};document.querySelectorAll('img,video[poster]').forEach(function(i){var u=i.poster||i.currentSrc||i.src||i.dataset.src;if(u&&/^https?:/.test(u))s[u]=1;});return JSON.stringify(Object.keys(s));})();"
    const val SEEK = "(function(d){var v=document.querySelector('video');if(v){v.currentTime=Math.max(0,v.currentTime+d);return v.currentTime+'/'+v.duration;}return '';})"
}
