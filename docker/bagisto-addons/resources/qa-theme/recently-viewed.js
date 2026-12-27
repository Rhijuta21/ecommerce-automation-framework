/* Bagisto -- additive storefront feature: a "Recently Viewed" strip.
   Deployed via the official Settings > Configuration > General > Content >
   Custom Scripts > "Custom Javascript" field (confirmed live to run on
   every storefront page), so it needs no Blade/package changes at all.
   Pure front-end, localStorage-only -- no new backend route, no change
   to any existing selector the QA automation suite depends on. */
(function () {
  "use strict";

  var STORAGE_KEY = "bagisto_recently_viewed";
  var MAX_ITEMS = 8;

  function readMeta(property) {
    var el = document.querySelector('meta[property="' + property + '"]');
    return el ? el.getAttribute("content") : null;
  }

  function currentProduct() {
    var title = readMeta("og:title");
    var image = readMeta("og:image");
    var priceEl = document.querySelector(".final-price");
    if (!title || !image || !priceEl) return null;
    return {
      title: title,
      image: image,
      price: priceEl.textContent.trim(),
      url: location.href,
    };
  }

  function load() {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]");
    } catch (e) {
      return [];
    }
  }

  function save(items) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
  }

  function remember(product) {
    var items = load().filter(function (p) {
      return p.url !== product.url;
    });
    items.unshift(product);
    save(items.slice(0, MAX_ITEMS));
  }

  function renderStrip() {
    var current = currentProduct();
    var items = load().filter(function (p) {
      return !current || p.url !== current.url;
    });
    if (!items.length) return;

    var footer = document.querySelector("footer");
    if (!footer || document.getElementById("bagisto-recently-viewed")) return;

    var section = document.createElement("section");
    section.id = "bagisto-recently-viewed";
    section.style.cssText = "max-width:1280px;margin:0 auto;padding:32px 20px;";

    var heading = document.createElement("h2");
    heading.textContent = "Recently Viewed";
    heading.style.cssText = "font-size:20px;font-weight:600;margin-bottom:16px;color:#1b4332;";
    section.appendChild(heading);

    var row = document.createElement("div");
    row.style.cssText = "display:flex;gap:16px;overflow-x:auto;padding-bottom:4px;";

    items.forEach(function (p) {
      var card = document.createElement("a");
      card.href = p.url;
      card.style.cssText =
        "flex:0 0 auto;width:160px;border:1px solid rgba(27,67,50,0.2);border-radius:10px;" +
        "padding:10px;text-decoration:none;color:inherit;";

      var img = document.createElement("img");
      img.src = p.image;
      img.alt = p.title;
      img.style.cssText = "width:100%;height:120px;object-fit:cover;border-radius:6px;margin-bottom:8px;";

      var name = document.createElement("div");
      name.textContent = p.title;
      name.style.cssText = "font-size:13px;line-height:1.3;margin-bottom:4px;max-height:2.6em;overflow:hidden;";

      var price = document.createElement("div");
      price.textContent = p.price;
      price.style.cssText = "font-size:13px;font-weight:600;color:#1b4332;";

      card.appendChild(img);
      card.appendChild(name);
      card.appendChild(price);
      row.appendChild(card);
    });

    section.appendChild(row);
    footer.parentNode.insertBefore(section, footer);
  }

  document.addEventListener("DOMContentLoaded", function () {
    var product = currentProduct();
    if (product) remember(product);
    renderStrip();
  });
})();
