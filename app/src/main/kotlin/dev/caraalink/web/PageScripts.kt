package dev.caraalink.web

import org.json.JSONObject

/** JavaScript run in the open page, on behalf of the car keyboard and the music buttons. */
object PageScripts {
    private const val FIELD = "var e=document.activeElement;while(e&&e.shadowRoot&&e.shadowRoot.activeElement)e=e.shadowRoot.activeElement;"
    private const val MEDIA = "var m=[].slice.call(document.querySelectorAll('video,audio'));var v=m.filter(function(x){return !x.paused})[0]||m.filter(function(x){return x.readyState>0})[0]||m[0];"

    /** 0: no text field has the focus, 1: one has, 2: a password field has. */
    const val EDITING = "(function(){${FIELD}return e&&(e.isContentEditable||e.tagName=='TEXTAREA'||" +
        "(e.tagName=='INPUT'&&!/^(button|checkbox|radio|submit|reset|image|range|file|color)\$/.test(e.type)))?(e.type=='password'?2:1):0})()"

    const val REVEAL = "(function(){${FIELD}if(e&&e.scrollIntoView)e.scrollIntoView({block:'center'})})()"

    /** execCommand keeps the caret and the page's own listeners working; the rest covers fields that refuse it. */
    fun insert(text: String) = "(function(t){${FIELD}if(!e)return;var b=e.value;if(document.execCommand('insertText',false,t)&&(b===undefined||e.value!==b))return;" +
        SET_VALUE + "set(b+t)})(${JSONObject.quote(text)})"

    const val BACKSPACE_SETTER = "var set=function(n){var p=e.tagName=='TEXTAREA'?HTMLTextAreaElement:HTMLInputElement;" +
        "Object.getOwnPropertyDescriptor(p.prototype,'value').set.call(e,n);e.dispatchEvent(new Event('input',{bubbles:true}))};"
    private const val SET_VALUE = "if(b===undefined)return;$BACKSPACE_SETTER"

    const val BACKSPACE = "(function(){${FIELD}if(!e)return;var b=e.value;document.execCommand('delete');if(b&&e.value===b){${BACKSPACE_SETTER}set(b.slice(0,-1))}})()"

    /** Everything typed since the last update, as one step: the page redoes its suggestions once, not per letter. */
    fun edit(deletes: Int, text: String) = BACKSPACE.plus(";").repeat(deletes) + if (text.isEmpty()) "" else insert(text)

    /** Enter as the page sees it; if the page doesn't take the key, submit its form. */
    const val ENTER = "(function(){${FIELD}if(!e)return;var o={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true};" +
        "var go=e.dispatchEvent(new KeyboardEvent('keydown',o));e.dispatchEvent(new KeyboardEvent('keyup',o));" +
        "if(go&&e.form){if(e.form.requestSubmit)e.form.requestSubmit();else e.form.submit()}})()"

    /** playing, muted (playing without sound), ended, paused, or none when the page has nothing to play. */
    const val STATE = "(function(){${MEDIA}var y=document.getElementById('movie_player');" +
        "if(v&&!v.paused&&!v.ended)return v.muted?'muted':'playing';" +
        // The end of an advert is not the end of the song.
        "if(y&&y.classList.contains('ad-showing'))return 'paused';" +
        "if((v&&v.ended)||(y&&y.getPlayerState&&y.getPlayerState()===0))return 'ended';return v?'paused':'none'})()"

    /** "[STATE]|second|length"; both 0 when unknown. */
    const val STATE_AND_TIME = "(function(){${MEDIA}var n=function(x){return isFinite(x)?Math.round(x):0};" +
        "return $STATE+'|'+(v?n(v.currentTime):0)+'|'+(v?n(v.duration):0)})()"

    /**
     * Whether the page draws its videos. Under the driving screen nobody sees them, and every frame of a hidden one
     * would still be drawn, encoded and sent to the car. The sound goes on.
     */
    fun drawVideo(on: Boolean) = "(function(on){var i='shashti-hide',s=document.getElementById(i);if(on){if(s)s.remove()}" +
        "else if(!s&&document.documentElement){s=document.createElement('style');s.id=i;s.textContent='video{visibility:hidden!important}';document.documentElement.appendChild(s)}})($on)"

    /** Through YouTube's own player where there is one, so its state follows. */
    const val PAUSE = "(function(){${MEDIA}var y=document.getElementById('movie_player');if(y&&y.pauseVideo)y.pauseVideo();" +
        "m.forEach(function(x){if(!x.paused)x.pause()})})()"

    const val PLAY = "(function(){${MEDIA}var y=document.getElementById('movie_player');if(y&&y.playVideo)y.playVideo();" +
        "if(v){v.muted=false;var p=v.play();if(p&&p.catch)p.catch(function(){})}})()"

    /**
     * Puts another video into the player that is already there: no page to load, and a full screen stays. Answers
     * false where there is no such player. The address and title follow, as the rest of the app goes by them.
     */
    fun switchTo(id: String) = "(function(d){var y=document.getElementById('movie_player');" +
        "if(location.pathname!='/watch'||!y||!y.loadVideoById||!y.getVideoData)return false;" +
        "try{y.loadVideoById(d)}catch(e){return false}history.replaceState(history.state,'','/watch?v='+d);var n=0;" +
        "var t=setInterval(function(){var i=y.getVideoData()||{};if(i.video_id==d&&i.title){document.title=i.title;clearInterval(t)}else if(++n>25)clearInterval(t)},200);" +
        "return true})(${JSONObject.quote(id)})"

    /** What the page itself made fill the screen, to do the same again on the next page. */
    const val FULL_SCREEN_ID = "(function(){var e=document.fullscreenElement;return e&&e.id||''})()"

    /** Makes the player fill the screen at the next touch, which must be a real one; the page never sees it. */
    fun fullScreenOnTouch(id: String) = "(function(d){${MEDIA}var e=(d&&document.getElementById(d))||document.getElementById('movie_player')||(v&&v.parentElement);" +
        "if(!e||document.fullscreenElement)return false;var k=['touchstart','touchend','pointerdown','pointerup','mousedown','mouseup','click'];" +
        "var h=function(x){x.stopImmediatePropagation();if(x.type=='click')x.preventDefault();" +
        "if((x.type=='touchend'||x.type=='click')&&!document.fullscreenElement){var p=e.requestFullscreen();if(p&&p.catch)p.catch(function(){})}};" +
        "k.forEach(function(t){window.addEventListener(t,h,{capture:true,passive:false})});" +
        "setTimeout(function(){k.forEach(function(t){window.removeEventListener(t,h,{capture:true})})},700);return true})(${JSONObject.quote(id)})"

    /** Ends the current track, so sites without a video list move on by themselves. */
    const val SKIP_TO_END = "(function(){${MEDIA}if(v&&isFinite(v.duration))v.currentTime=v.duration})()"

    /** The id of the first YouTube video linked from the page that isn't in [except]; empty when none is there yet. */
    fun firstVideo(except: Collection<String>) = "(function(x){var a=document.querySelectorAll('a[href*=\"/watch?\"]');" +
        "for(var i=0;i<a.length;i++){var m=/[?&]v=([\\w-]{6,20})/.exec(a[i].href);if(m&&x.indexOf(m[1])<0)return m[1]}return ''})(${org.json.JSONArray(except.toList())})"
}
