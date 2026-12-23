package com.kotoyomi.app.ui.reader

import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.html.cssSelector

/**
 * JavaScript that runs inside the book's pages. It remembers the first words on the page, so that the
 * same words can be found again after the text was laid out differently.
 */
object PageScript {
  /** Remembers the page and returns its first words as the text of a locator, or null. */
  const val REMEMBER_PLACE = "kotoyomi.remember()"

  /** The same while the text is still being laid out: only returns the words, wherever they are. */
  const val REMEMBERED_PLACE = "kotoyomi.remember(true)"

  /** Goes back to the remembered words. */
  const val RETURN_TO_PLACE = "kotoyomi.restore()"

  /** The first words of the page, to recognise it by in a list. */
  const val PAGE_TEXT = "kotoyomi.pageText()"

  const val IS_AT_FILE_START = "document.scrollingElement.scrollLeft < innerWidth / 2"
  const val IS_AT_FILE_END =
    "document.scrollingElement.scrollLeft + innerWidth * 1.5 > document.scrollingElement.scrollWidth"

  fun fileIs(href: String) = "location.pathname.endsWith(${JSONObject.quote("/$href")})"

  /** The index of the last of these element ids that starts on or before this page, or -1. */
  fun lastStarted(ids: List<String>) = "kotoyomi.lastStarted(${JSONArray(ids)})"

  /** The indexes of the locators whose text is on this page. */
  fun onThisPage(places: List<Locator>) =
    "kotoyomi.onThisPage(${JSONArray(places.map { it.text.toJSON() })})"

  /** Whether the sentence at [place] starts on this page, or null when it is not in the file. */
  fun hasSentence(place: Locator): String {
    val element = place.locations.cssSelector.orEmpty()
    return "kotoyomi.hasSentence(${JSONObject.quote(place.text.highlight.orEmpty())}, " +
      "${JSONObject.quote(place.text.before.orEmpty())}, ${JSONObject.quote(element)})"
  }

  /** Defines the functions the first time it runs in a file of the book. */
  const val SETUP =
    """window.kotoyomi = window.kotoyomi || (function() {
      let place = null;
      let index = null;
      let flat = null;

      // The whole text of the file, and where each text node starts in it.
      function text() {
        if (index) return index;
        const nodes = [];
        let all = '';
        const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
        while (walker.nextNode()) {
          nodes.push({ node: walker.currentNode, start: all.length });
          all += walker.currentNode.data;
        }
        index = { all, nodes };
        return index;
      }

      function offsetOf(range) {
        const entry = text().nodes.find(entry => entry.node === range.startContainer);
        return entry ? entry.start + range.startOffset : -1;
      }

      function characterAt(offset) {
        const nodes = text().nodes;
        let low = 0;
        let high = nodes.length - 1;
        while (low < high) {
          const middle = Math.ceil((low + high) / 2);
          if (nodes[middle].start <= offset) low = middle; else high = middle - 1;
        }
        const { node, start } = nodes[low];
        const range = document.createRange();
        range.setStart(node, Math.min(offset - start, node.length));
        range.setEnd(node, Math.min(offset - start + 1, node.length));
        return range;
      }

      // The text without white space. Sentences are given to us with other line breaks, and without
      // the spaces between words that are styled separately.
      function flatText() {
        if (flat) return flat;
        const all = text().all;
        const offsets = [];
        let result = '';
        for (let i = 0; i < all.length; i++) {
          if (/\s/.test(all[i])) continue;
          result += all[i];
          offsets.push(i);
        }
        flat = { result, offsets };
        return flat;
      }

      function isOnPage(range) {
        const box = range.getBoundingClientRect();
        return box.width > 0 && box.left >= -1 && box.left < innerWidth - 1;
      }

      function firstCharacter() {
        for (let y = 4; y < innerHeight; y += 10) {
          for (const x of [0.12, 0.3, 0.5]) {
            const range = document.caretRangeFromPoint(innerWidth * x, y);
            const node = range && range.startContainer;
            if (!node || node.nodeType !== 3 || !node.data.trim()) continue;
            const start = Math.min(range.startOffset, node.length - 1);
            range.setStart(node, start);
            range.setEnd(node, start + 1);
            if (isOnPage(range)) return range;
          }
        }
        return null;
      }

      return {
        remember(keep) {
          // A remembered place still in view is better than a new one, which could drift.
          if (!place || (!keep && !isOnPage(place))) place = firstCharacter();
          const offset = place ? offsetOf(place) : -1;
          if (offset < 0) return null;
          const all = text().all;
          return {
            before: all.slice(Math.max(0, offset - 40), offset),
            highlight: all.slice(offset, offset + 20),
            after: all.slice(offset + 20, offset + 60)
          };
        },
        restore() {
          if (!place) return;
          const page = document.scrollingElement;
          const left = place.getBoundingClientRect().left + page.scrollLeft;
          readium.scrollToPosition(Math.min(1, Math.max(0, left / page.scrollWidth)));
        },
        pageText() {
          const first = firstCharacter();
          const offset = first ? offsetOf(first) : -1;
          if (offset < 0) return '';
          const all = text().all;
          let start = offset;
          while (start > 0 && offset - start < 20 && /\S/.test(all[start - 1])) start--;
          const words = all.slice(start, start + 200).trim().replace(/\s+/g, ' ');
          return words.length <= 90 ? words : words.slice(0, 90).replace(/\W+\S*$/, '');
        },
        lastStarted(ids) {
          let last = -1;
          ids.forEach((id, index) => {
            const element = id && document.getElementById(id);
            if (!element || element.getBoundingClientRect().left < innerWidth - 1) last = index;
          });
          return last;
        },
        hasSentence(sentence, before, selector) {
          const { result, offsets } = flatText();
          const tidy = words => words.replace(/\s+/g, '');
          const quote = tidy(sentence);
          const element = selector && document.querySelector(selector);
          const first = element && text().nodes.find(entry => element.contains(entry.node));
          const from = first ? offsets.findIndex(offset => offset >= first.start) : 0;
          // The words before it tell apart sentences that occur twice.
          const lead = tidy(before).slice(-20);
          let at = result.indexOf(lead + quote, Math.max(0, from - lead.length));
          at = at >= 0 ? at + lead.length : result.indexOf(quote, from);
          return at >= 0 ? isOnPage(characterAt(offsets[at])) : null;
        },
        onThisPage(quotes) {
          return quotes.map((quote, index) => {
            const before = quote.before || '';
            const at = text().all.indexOf(before + quote.highlight + (quote.after || ''));
            return at >= 0 && isOnPage(characterAt(at + before.length)) ? index : -1;
          }).filter(index => index >= 0);
        }
      };
    })();"""
}
