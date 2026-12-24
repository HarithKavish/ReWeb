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
 * like: planes painted in the page's own few greys. Whatever is not recognised is left as
 * Google made it. The script starts with the page, so that the greys are never drawn.
 * Only colours, corners and side margins change; nothing is read out, hidden, moved or blocked.
 */
object GoogleLook {

    /**
     * @property veil lies over the whole page when Google shows the other theme than the browser,
     *   so that its text stays readable, and thin when they agree
     * @property soft is for small buttons and chips
     * @property over is for what opens over other content, which must not show through
     */
    data class Colors(
        @ColorInt val pane: Int,
        @ColorInt val line: Int,
        @ColorInt val veil: Int,
        @ColorInt val soft: Int,
        @ColorInt val over: Int
    )

    /** The script for a browser that is [isDark] and [isGlassy] now; [context] is only for colours. */
    fun scriptFor(context: Context, isDark: Boolean, isGlassy: Boolean): String {
        fun colors(dark: Boolean): Colors {
            val config = Configuration(context.resources.configuration)
            val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            config.uiMode = config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or night
            val themed = context.createConfigurationContext(config)
            fun colour(id: Int) = ContextCompat.getColor(themed, id)
            if (!isGlassy) {
                return Colors(
                    pane = colour(R.color.card),
                    line = Color.TRANSPARENT,
                    veil = colour(R.color.page),
                    soft = colour(R.color.tonal),
                    over = colour(R.color.sheet)
                )
            }
            val veil = colour(R.color.glass_result_veil)
            return Colors(
                pane = colour(R.color.glass_result),
                line = colour(R.color.glass_hairline),
                veil = if (dark == isDark) veil else ColorUtils.setAlphaComponent(veil, OTHER_THEME_VEIL),
                soft = colour(R.color.glass_tonal),
                over = colour(R.color.glass_thick)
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

    private fun Colors.toJs() = listOf(pane, line, veil, soft, over).joinToString(",", "[", "]") { "'${css(it)}'" }

    private fun css(@ColorInt color: Int): String = String.format(
        Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
        Color.red(color), Color.green(color), Color.blue(color), Color.alpha(color) / 255f
    )

    private const val SCRIPT = """
        (function () {
          try {
            if (!/^(www\.|m\.)?google\.[a-z.]+$/.test(location.hostname)) return 0;
            var light = LIGHT_COLOURS, night = DARK_COLOURS, key = light.concat(night).join();
            if (window.__reweb && window.__reweb.key === key) { window.__reweb.dress(); return 1; }
            var PAGE = 'rgba(128, 128, 128, 0.004)';
            var root, body, dark, use, page, soft, style, rules, seen = [];
            function rgb(c) {
              var m = /^rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)$/.exec(c);
              return m ? [+m[1], +m[2], +m[3], m[4] === undefined ? 1 : +m[4]] : null;
            }
            // A plain plane is grey and close to the page's own brightness.
            function plain(c) {
              if (!c || c[3] < 0.9) return false;
              var hi = Math.max(c[0], c[1], c[2]), lo = Math.min(c[0], c[1], c[2]);
              return hi - lo <= 14 && (dark ? hi <= 96 : lo >= 222);
            }
            function isPlane(colour) { return colour === PAGE || colour === soft || plain(rgb(colour)); }
            function fades(image) {
              return /gradient/.test(image) && (image.match(/rgba?\([^)]*\)/g) || []).some(function (c) { return plain(rgb(c)); });
            }

            function begin() {
              var s = getComputedStyle(body), ink = rgb(s.color) || [0, 0, 0];
              // Google's own ink says which theme it is in, whatever the browser is in.
              dark = ink[0] + ink[1] + ink[2] > 380;
              use = dark ? night : light;
              page = rgb(s.backgroundColor);
              if (!plain(page)) page = dark ? [34, 36, 42, 1] : [255, 255, 255, 1];
              rules = document.createElement('style');
              rules.id = 'reweb-planes';
              style = document.createElement('style');
              style.id = 'reweb-look';
              style.textContent =
                'html{background:' + use[2] + '!important}' +
                'body,#gsr,[data-rw="clear"],[data-rw="card"] [data-rw="clear"]{background-color:transparent!important}' +
                '[data-rw="fade"]{background-image:none!important}' +
                '[data-rw-cut]{-webkit-mask-image:linear-gradient(#000 var(--reweb-end),transparent calc(var(--reweb-end) + 70px))}' +
                '[data-rw="card"],[data-rw="pill"]{background-color:' + use[0] + '!important;' +
                'box-shadow:inset 0 0 0 1px ' + use[1] + '!important}' +
                '[data-rw="card"]{border-radius:20px!important;margin-left:10px!important;margin-right:10px!important;' +
                'width:auto!important;overflow:hidden!important}' +
                '[data-rw="over"]{background-color:' + use[4] + '!important}' +
                '[data-rw-over]{-webkit-backdrop-filter:blur(20px);backdrop-filter:blur(20px)}';
              (document.head || root).appendChild(rules);
              (document.head || root).appendChild(style);
              // As the browser itself writes the colour out.
              style.style.color = use[3];
              soft = style.style.color;
              style.removeAttribute('style');
            }

            // Google names its few greys once and uses the names everywhere. What is painted with
            // them is known from its style sheets, so it can change before it is ever drawn.
            var names = {};
            function planeOf(value) {
              var m = /^var\((--[\w-]+)\)$/.exec((value || '').trim());
              // White is written out for much else than pages, but the dark page's grey is not.
              if (!m) return dark && (rgb(value) || []).join() === page.join() ? PAGE : null;
              if (!(m[1] in names)) {
                style.style.color = '';
                style.style.color = getComputedStyle(body).getPropertyValue(m[1]).trim();
                var c = rgb(style.style.color);
                names[m[1]] = !plain(c) ? null : c.join() === page.join() ? PAGE : soft;
              }
              return names[m[1]];
            }
            function readRules(list, out) {
              for (var i = 0; i < list.length; i++) {
                var r = list[i];
                if (r.selectorText && r.style) {
                  var to = planeOf(r.style.backgroundColor || r.style.background || r.style.getPropertyValue('background'));
                  if (to) out.push(':where(' + r.selectorText + '){background-color:' + to + '!important}');
                } else if (r.cssRules && (!r.media || matchMedia(r.media.mediaText).matches)) readRules(r.cssRules, out);
              }
            }
            function readSheets() {
              var out = [];
              for (var i = 0; i < document.styleSheets.length; i++) {
                var sheet = document.styleSheets[i];
                if (seen.indexOf(sheet) >= 0 || sheet.ownerNode === rules || sheet.ownerNode === style) continue;
                seen.push(sheet);
                try { readRules(sheet.cssRules, out); } catch (e) {}
              }
              if (out.length) {
                rules.appendChild(document.createTextNode(out.join('\n')));
                style.removeAttribute('style');
              }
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
            function mark() {
              var w = root.clientWidth;
              openCuts();
              (function walk(el, inCard, inHead) {
                for (var k = el.firstElementChild; k; k = k.nextElementSibling) {
                  if (skip.test(k.tagName)) continue;
                  var s = getComputedStyle(k);
                  var was = k.getAttribute('data-rw');
                  // What lies over other content must hide it, and is told before it opens.
                  var over = s.position === 'fixed' || s.position === 'sticky' || (s.position === 'absolute' && +s.zIndex > 0);
                  if (over && !was && isPlane(s.backgroundColor)) {
                    k.setAttribute('data-rw', was = parseFloat(s.borderTopLeftRadius) >= 16 && k.offsetHeight && k.offsetHeight <= 100 ? 'pill' : 'over');
                    k.setAttribute('data-rw-over', '');
                  }
                  if (s.display === 'none') continue;
                  var card = inCard, head = inHead || k.tagName === 'HEADER' || k.getAttribute('role') === 'navigation';
                  if (s.display !== 'contents' && s.display !== 'inline') {
                    var b = k.getBoundingClientRect();
                    // Nothing that wide is inside something narrow.
                    if (b.width > 0 && b.width < w * 0.6 && b.height > 0) continue;
                    if (was === 'card' || was === 'over' || s.position === 'fixed') card = true;
                    else if (!was && isPlane(s.backgroundColor)) {
                      if (parseFloat(s.borderTopLeftRadius) >= 16) {
                        k.setAttribute('data-rw', 'pill');
                        if (s.position === 'absolute') k.setAttribute('data-rw-over', '');
                      } else if (!inCard && !head && b.width >= w * 0.94 && b.height >= 72 && results &&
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
              })(body, false, false);
            }

            // Pictures lie edge to edge as they are; only a list of results is made of cards.
            var results = !/[?&]udm=2(&|$)/.test(location.search);
            function dress() {
              if (!document.body) return;
              colour();
              mark();
            }
            var sheets = 0;
            function colour() {
              root = document.documentElement;
              body = document.body;
              if (!style) begin();
              readSheets();
              sheets = document.styleSheets.length;
            }
            // Runs before each picture of a page that is still arriving, unless that is slow here.
            var cost = 0, last = 0, due = false;
            function soon() {
              if (due) return;
              due = true;
              var run = function () {
                due = false;
                var t = performance.now();
                try { dress(); } catch (e) {}
                last = performance.now();
                cost = last - t;
              };
              var wait = last + cost * 4 - performance.now();
              if (wait > 16) setTimeout(run, wait); else requestAnimationFrame(run);
            }
            if (window.__reweb) window.__reweb.stop();
            var watch = new MutationObserver(function () {
              // The plain colours cannot wait for the next picture: this may be the first one.
              if (document.body && (!style || document.styleSheets.length !== sheets)) { try { colour(); } catch (e) {} }
              soon();
            });
            var tapped = function () { soon(); setTimeout(soon, 300); };
            window.__reweb = {
              key: key,
              dress: dress,
              stop: function () {
                watch.disconnect();
                document.removeEventListener('click', tapped, true);
                document.removeEventListener('focusin', tapped, true);
                if (style) { style.remove(); rules.remove(); }
              }
            };
            // The colours may have changed since the last time.
            dress();
            watch.observe(document, { childList: true, subtree: true });
            document.addEventListener('click', tapped, true);
            document.addEventListener('focusin', tapped, true);
            return 1;
          } catch (e) { return 0; }
        })();
    """
}
