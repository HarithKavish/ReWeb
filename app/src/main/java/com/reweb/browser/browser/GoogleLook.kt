package com.reweb.browser.browser

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.reweb.browser.R
import java.util.Locale

/**
 * Gives Google's search pages the browser's own look: its background in place of Google's grey,
 * and each result on a pane like the browser's cards.
 *
 * Google's class names are scrambled and change often, so blocks are told by what they look
 * like: plain planes as wide as the page. Whatever is not recognised is left as Google made it.
 * Only colours, corners and side margins change; nothing is read out, hidden, moved or blocked.
 */
object GoogleLook {

    /**
     * @property veil lies over the whole page when Google shows the other theme than the browser,
     *   so that its text stays readable, and thin when they agree
     */
    data class Colors(@ColorInt val pane: Int, @ColorInt val line: Int, @ColorInt val veil: Int)

    /** The script for a browser that is [isDark] and [isGlassy] now; [context] is only for colours. */
    fun scriptFor(context: Context, isDark: Boolean, isGlassy: Boolean): String {
        fun colors(dark: Boolean): Colors {
            val config = Configuration(context.resources.configuration)
            val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            config.uiMode = config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or night
            val themed = context.createConfigurationContext(config)
            fun colour(id: Int) = ContextCompat.getColor(themed, id)
            if (!isGlassy) return Colors(colour(R.color.card), Color.TRANSPARENT, colour(R.color.page))
            val veil = colour(R.color.glass_result_veil)
            return Colors(
                pane = colour(R.color.glass_result),
                line = colour(R.color.glass_hairline),
                veil = if (dark == isDark) veil else ColorUtils.setAlphaComponent(veil, OTHER_THEME_VEIL)
            )
        }
        return script(light = colors(false), dark = colors(true))
    }

    private const val OTHER_THEME_VEIL = 0xE6

    private val HOST = Regex("""(www\.|m\.)?google\.(com|[a-z]{2}|com?\.[a-z]{2})""")
    private val PATHS = setOf("", "/", "/search", "/webhp")

    /** Exactly Google Search, and not its other services or a name that only looks like it. */
    fun covers(url: String?): Boolean {
        if (url == null || UrlUtils.schemeOf(url) != "https") return false
        val host = UrlUtils.hostOf(url)?.lowercase(Locale.ROOT) ?: return false
        if (!HOST.matches(host)) return false
        val path = url.substringAfter("://").substringBefore('?').substringBefore('#')
            .let { if ('/' in it) "/" + it.substringAfter('/') else "" }
        return path in PATHS
    }

    /** Answers 1 once the page wears the look, and 0 when it is not a page to dress. */
    fun script(light: Colors, dark: Colors): String = SCRIPT
        .replace("LIGHT_COLOURS", light.toJs())
        .replace("DARK_COLOURS", dark.toJs())

    /** Whether [answer] to [script] says that the page is dressed. */
    fun isDressed(answer: String?): Boolean = answer == "1"

    private fun Colors.toJs() = "['${css(pane)}','${css(line)}','${css(veil)}']"

    private fun css(@ColorInt color: Int): String = String.format(
        Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
        Color.red(color), Color.green(color), Color.blue(color), Color.alpha(color) / 255f
    )

    private const val SCRIPT = """
        (function () {
          try {
            var root = document.documentElement, body = document.body;
            if (!body || !(document.getElementById('tsf') || document.querySelector('form[action="/search"]'))) return 0;
            function rgb(c) {
              var m = /^rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)$/.exec(c);
              return m ? [+m[1], +m[2], +m[3], m[4] === undefined ? 1 : +m[4]] : null;
            }
            // Google's own ink says which theme it is in, whatever the browser is in.
            var ink = rgb(getComputedStyle(body).color) || [0, 0, 0];
            var dark = ink[0] + ink[1] + ink[2] > 380, use = dark ? DARK_COLOURS : LIGHT_COLOURS;
            var style = document.getElementById('reweb-look');
            if (!style) {
              style = document.createElement('style');
              style.id = 'reweb-look';
              (document.head || root).appendChild(style);
            }
            var css =
              'html{background:' + use[2] + '!important}' +
              'body,#gsr,[data-rw="clear"],[data-rw="card"] [data-rw="clear"]{background-color:transparent!important}' +
              '[data-rw="fade"]{background-image:none!important}' +
              '[data-rw-cut]{-webkit-mask-image:linear-gradient(#000 var(--reweb-end),transparent calc(var(--reweb-end) + 70px))}' +
              '[data-rw="card"],[data-rw="pill"]{background-color:' + use[0] + '!important;' +
              'box-shadow:inset 0 0 0 1px ' + use[1] + '!important}' +
              '[data-rw="card"]{border-radius:20px!important;margin-left:10px!important;margin-right:10px!important;' +
              'width:auto!important;overflow:hidden!important}';
            if (style.textContent !== css) style.textContent = css;

            // A plain plane is grey and close to the page's own brightness.
            function plain(c) {
              if (!c || c[3] < 0.9) return false;
              var hi = Math.max(c[0], c[1], c[2]), lo = Math.min(c[0], c[1], c[2]);
              return hi - lo <= 14 && (dark ? hi <= 96 : lo >= 222);
            }
            function fades(image) {
              return /gradient/.test(image) && (image.match(/rgba?\([^)]*\)/g) || []).some(function (c) { return plain(rgb(c)); });
            }
            // Text that was cut off and has since been opened is shown whole again.
            function openCuts() {
              var cuts = document.querySelectorAll('[data-rw-cut]');
              for (var i = 0; i < cuts.length; i++) {
                var fade = cuts[i].nextElementSibling;
                if (!fade || fade.getAttribute('data-rw') !== 'fade' || !fade.offsetHeight ||
                    getComputedStyle(fade).opacity === '0' || getComputedStyle(fade).visibility === 'hidden')
                  cuts[i].removeAttribute('data-rw-cut');
              }
            }
            var skip = /^(IMG|SVG|VIDEO|CANVAS|IFRAME|SCRIPT|STYLE|INPUT|TEXTAREA|BUTTON|G-IMG)$/i;
            function mark(top) {
              var w = root.clientWidth;
              openCuts();
              (function walk(el, inCard, inHead) {
                for (var k = el.firstElementChild; k; k = k.nextElementSibling) {
                  if (skip.test(k.tagName)) continue;
                  var s = getComputedStyle(k);
                  if (s.display === 'none') continue;
                  var card = inCard, head = inHead || k.tagName === 'HEADER' || k.getAttribute('role') === 'navigation';
                  var was = k.getAttribute('data-rw');
                  if (s.display !== 'contents' && s.display !== 'inline') {
                    var b = k.getBoundingClientRect();
                    // Nothing that wide is inside something narrow.
                    if (b.width > 0 && b.width < w * 0.6 && b.height > 0) continue;
                    var floats = s.position === 'fixed';
                    if (floats) continue;
                    if (was === 'card') card = true;
                    else if (!was && plain(rgb(s.backgroundColor))) {
                      if (parseFloat(s.borderTopLeftRadius) >= 16) k.setAttribute('data-rw', 'pill');
                      else if (!inCard && !head && b.width >= w * 0.94 && b.height >= 72 &&
                               s.position !== 'absolute' && !k.querySelector('#center_col,#rso')) {
                        // Google cuts long blocks short in a box round them; the corners go on that.
                        var at = k, p = k.parentElement;
                        for (var up = 0; up < 5 && p && p !== body; up++, p = p.parentElement)
                          if (p.clientHeight && p.clientHeight < at.clientHeight - 1) { at = p; break; }
                        if (at !== k) k.setAttribute('data-rw', 'clear');
                        at.setAttribute('data-rw', 'card');
                        card = true;
                      } else k.setAttribute('data-rw', 'clear');
                    } else if (!was && fades(s.backgroundImage)) {
                      k.setAttribute('data-rw', 'fade');
                      // It hid the end of a cut-off text by painting over it. On glass the text itself fades.
                      var text = k.previousElementSibling;
                      if (s.position === 'absolute' && text) {
                        text.style.setProperty('--reweb-end', (b.top - text.getBoundingClientRect().top) + 'px');
                        text.setAttribute('data-rw-cut', '');
                      }
                    }
                  }
                  walk(k, card, head);
                }
              })(top, false, false);
            }
            mark(body);
            // Results that arrive later, as more are asked for.
            if (!window.__rewebWatch && window.MutationObserver) {
              var due = 0;
              var again = function () {
                if (due) return;
                due = setTimeout(function () { due = 0; try { mark(document.body); } catch (e) {} }, 300);
              };
              window.__rewebWatch = new MutationObserver(again);
              document.addEventListener('click', again, { capture: true, passive: true });
              window.__rewebWatch.observe(root, { childList: true, subtree: true });
            }
            return 1;
          } catch (e) { return 0; }
        })();
    """
}
