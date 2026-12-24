package com.kotoyomi.app.data.library

import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.resource.TransformingContainer
import org.readium.r2.shared.util.resource.TransformingResource

/**
 * Some books push all their text to one side, or add wide margins of their own. This takes those
 * away while the page loads, before it shows, so that every book gets the margins of the settings.
 */
internal fun Publication.Builder.evenMargins() {
  // Those pages are drawn like pictures, with everything in its place.
  if (manifest.metadata.layout == Layout.FIXED) return
  val pages = manifest.readingOrder.map { it.url().normalize() }.toSet()
  container =
    TransformingContainer(container) { url, resource ->
      if (url.normalize() !in pages) resource
      else TransformingResource(resource) { Try.success(withEvenMargins(it)) }
    }
}

/** Adds the script to the end of a page. */
internal fun withEvenMargins(page: ByteArray): ByteArray {
  // This keeps every byte as it is, whatever the encoding of the page.
  val text = page.toString(Charsets.ISO_8859_1)
  val end = text.lastIndexOf("</body", ignoreCase = true)
  if (end < 0) return page
  return buildString(text.length + SCRIPT.length) {
      append(text, 0, end)
      append(SCRIPT)
      append(text, end, text.length)
    }
    .toByteArray(Charsets.ISO_8859_1)
}

/**
 * Margins that most of the text shares are those of the page. Any others are there for a reason,
 * such as a quote, a list or a line of a poem, and stay, unless they push a good part of the text
 * to one side. The first line of a paragraph keeps its indent too, unless it is centered.
 */
private const val SCRIPT =
  """<script type="text/javascript">//<![CDATA[
(function() {
  document.currentScript.remove();
  const blocks = [];
  const lengths = new Map();
  let all = 0;
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) all += walker.currentNode.data.trim().length;
  document.body.querySelectorAll('p, div, section, article, blockquote, h1, h2, h3, h4, h5, h6')
    .forEach(element => {
      if (element.closest('li, dd, table, figure, aside')) return;
      const style = getComputedStyle(element);
      if (style.display !== 'block' || style.float !== 'none') return;
      const left = parseFloat(style.marginLeft) || 0;
      const right = parseFloat(style.marginRight) || 0;
      const indent = parseFloat(style.textIndent) || 0;
      const centered = style.textAlign.endsWith('center');
      // A first line that starts further out needs that much room.
      const start = left + Math.min(0, indent);
      const margins = Math.round(start) + ' ' + Math.round(right);
      const size = parseFloat(style.fontSize);
      blocks.push({ element, left, right, start, margins, indent, centered, size });
      lengths.set(margins, (lengths.get(margins) || 0) + element.textContent.trim().length);
    });
  blocks.forEach(({ element, left, right, start, margins, indent, centered, size }) => {
    const set = (name, value) => element.style.setProperty(name, value / size + 'em', 'important');
    const share = lengths.get(margins) / all;
    // A short page, such as a dedication, can be all quote.
    const isPage = share >= 0.5 && all >= 1000;
    const isLopsided = Math.abs(start - right) >= 1 && (centered || share >= 0.25);
    if (centered && indent) set('text-indent', 0);
    if (!isPage && !isLopsided) return;
    const kept = isPage ? 0 : Math.min(start, right);
    set('margin-left', left - start + kept);
    set('margin-right', kept);
  });
})();
//]]></script>"""
