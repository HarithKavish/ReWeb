package com.reweb.browser.browser

import android.graphics.Color
import androidx.annotation.ColorInt

/**
 * What a page has along its top and bottom edges, where the browser's pills float over it.
 *
 * @property pinnedTop the site keeps something of its own there, which a pill would cover for good
 * @property overflowPermille how much longer than the screen the page is, in thousandths of the screen
 * @property topColor the page's colour at that edge, or null when it cannot be told
 */
data class PageEdges(
    val pinnedTop: Boolean,
    val pinnedBottom: Boolean,
    val overflowPermille: Int,
    @ColorInt val topColor: Int?,
    @ColorInt val bottomColor: Int?
) {
    companion object {
        /**
         * Looks at what is drawn at a few points along both edges. Only reads the page. The
         * answer is the page's word, so it decides nothing but where the page is placed.
         */
        const val SCRIPT = """
            (function () {
              try {
                var w = window.innerWidth, h = window.innerHeight, root = document.documentElement;
                function at(x, y) { return document.elementFromPoint(x, y); }
                function pinned(el) {
                  for (; el && el !== root; el = el.parentElement) {
                    var p = getComputedStyle(el).position;
                    if (p === 'fixed' || p === 'sticky' || p === '-webkit-sticky') return true;
                  }
                  return false;
                }
                function anyPinned(ys) {
                  for (var i = 0; i < ys.length; i++)
                    for (var x = 0.1; x < 1; x += 0.2)
                      if (pinned(at(w * x, ys[i]))) return 1;
                  return 0;
                }
                function colour(el) {
                  // The body's colour fills the whole page, its margins too.
                  if (!el || el === root) el = document.body || root;
                  for (; el; el = el.parentElement) {
                    var c = getComputedStyle(el).backgroundColor;
                    var m = /^rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)$/.exec(c);
                    if (!m) return -1;
                    if (m[4] === undefined || +m[4] > 0.95) return (+m[1] << 16) | (+m[2] << 8) | +m[3];
                  }
                  return 0xFFFFFF;
                }
                var tall = (document.scrollingElement || root).scrollHeight;
                var locked = /hidden|clip/.test(getComputedStyle(root).overflowY) ||
                  (document.body && /hidden|clip/.test(getComputedStyle(document.body).overflowY));
                return [anyPinned([4, 30]), anyPinned([h - 4, h - 40]),
                  locked ? 0 : Math.min(9999, Math.max(0, Math.round((tall - h) * 1000 / h))),
                  colour(at(w / 2, 4)), colour(at(w / 2, h - 4))].join(',');
              } catch (e) { return ''; }
            })();
        """

        /** Null for anything but a well-formed answer: no JavaScript, or a page still on its way. */
        fun parse(answer: String?): PageEdges? {
            val parts = answer?.trim('"')?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
            if (parts.size != 5) return null
            return PageEdges(parts[0] == 1, parts[1] == 1, parts[2], opaque(parts[3]), opaque(parts[4]))
        }

        private fun opaque(rgb: Int): Int? = if (rgb in 0..0xFFFFFF) rgb or Color.BLACK else null
    }
}
