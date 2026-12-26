(function () {
  "use strict";

  /* ==================== COPY HELPER (HTTP-SAFE) ==================== */
  function fallbackCopy(text) {
    var ta = document.createElement("textarea");
    ta.value = text;
    ta.setAttribute("readonly", "");
    ta.style.position = "fixed";
    ta.style.top = "-9999px";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    ta.setSelectionRange(0, text.length);
    var ok = false;
    try { ok = document.execCommand("copy"); } catch (e) { ok = false; }
    document.body.removeChild(ta);
    return ok;
  }

  function copyText(text, btn) {
    var markCopied = function () {
      var prev = btn.textContent;
      btn.textContent = "Copiado ✓";
      btn.classList.add("copied");
      setTimeout(function () {
        btn.textContent = prev;
        btn.classList.remove("copied");
      }, 1400);
    };
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(markCopied).catch(function () {
        if (fallbackCopy(text)) markCopied();
      });
    } else if (fallbackCopy(text)) {
      markCopied();
    }
  }

  /* ==================== SPA ROUTER ==================== */
  var views = Array.prototype.slice.call(document.querySelectorAll(".view-panel"));
  var viewOrder = views.map(function (v) { return v.id.replace(/^view-/, ""); });
  var navLinks = Array.prototype.slice.call(document.querySelectorAll(".sidebar a[data-view]"));
  var sidebar = document.getElementById("sidebar");

  function forceScrollTop() {
    window.scrollTo(0, 0);
    document.documentElement.scrollTop = 0;
    document.body.scrollTop = 0;
  }

  function getActiveViewName() {
    var raw = (window.location.hash || "").replace(/^#\/?/, "").split("?")[0];
    if (raw && viewOrder.indexOf(raw) !== -1) return raw;
    return viewOrder[0] || "";
  }

  function showView(name, updateHash, skipScrollReset) {
    if (viewOrder.indexOf(name) === -1) name = viewOrder[0];
    views.forEach(function (v) {
      v.classList.toggle("active", v.id === "view-" + name);
    });
    navLinks.forEach(function (a) {
      a.classList.toggle("active", a.getAttribute("data-view") === name);
    });
    if (sidebar) sidebar.classList.remove("open");
    if (updateHash && window.location.hash !== "#/" + name) {
      window.location.hash = "#/" + name;
    }
    if (!skipScrollReset) {
      forceScrollTop();
      requestAnimationFrame(forceScrollTop);
    }
  }

  window.addEventListener("hashchange", function () {
    showView(getActiveViewName(), false, false);
  });

  if (views.length > 0) {
    showView(getActiveViewName(), false, false);
  }

  /* ==================== GLOBAL CLICK DELEGATION ==================== */
  document.addEventListener("click", function (ev) {
    var copyBtn = ev.target.closest(".cmd-copy");
    if (copyBtn) {
      var box = copyBtn.closest(".cmd-box");
      var code = box ? box.querySelector("code") : null;
      var text = copyBtn.getAttribute("data-copy") || (code ? code.textContent : "");
      if (text) copyText(text.trim(), copyBtn);
      return;
    }

    var navTarget = ev.target.closest("[data-view]");
    if (navTarget && !ev.target.closest(".cmd-copy")) {
      ev.preventDefault();
      var targetView = navTarget.getAttribute("data-view");
      showView(targetView, true, false);
      var jumpTab = navTarget.getAttribute("data-open-subtab");
      if (jumpTab) {
        var btn = document.querySelector("#view-" + targetView + " .subtab-btn[data-subtab='" + jumpTab + "']");
        if (btn) btn.click();
      }
      closeSearchDropdown();
      return;
    }

    var subBtn = ev.target.closest(".subtab-btn");
    if (subBtn) {
      var group = subBtn.getAttribute("data-subtab-group") || "default";
      var key = subBtn.getAttribute("data-subtab");
      var scope = subBtn.closest(".view-panel") || document;
      scope.querySelectorAll(".subtab-btn[data-subtab-group='" + group + "']").forEach(function (b) {
        b.classList.toggle("active", b === subBtn);
      });
      scope.querySelectorAll(".subtab-panel[data-subtab-group='" + group + "']").forEach(function (p) {
        p.classList.toggle("active", p.getAttribute("data-subtab-panel") === key);
      });
      return;
    }

    var pill = ev.target.closest(".pill-btn[data-filter]");
    if (pill) {
      var fGroup = pill.getAttribute("data-filter-group");
      var fVal = pill.getAttribute("data-filter");
      var host = pill.closest(".view-panel") || document;
      host.querySelectorAll(".pill-btn[data-filter-group='" + fGroup + "']").forEach(function (b) {
        b.classList.toggle("active", b === pill);
      });
      applyScopedFilters(host, fGroup, fVal);
      return;
    }

    var img = ev.target.closest("img[data-lightbox]");
    if (img) {
      openLightbox(img.getAttribute("src"), img.getAttribute("data-lightbox") || img.alt || "");
    }
  });

  function applyScopedFilters(host, fGroup, fVal) {
    var items = host.querySelectorAll("[data-filter-item='" + fGroup + "']");
    var shown = 0;
    items.forEach(function (el) {
      var cats = (el.getAttribute("data-cat") || "").split(/\s+/);
      var show = fVal === "all" || cats.indexOf(fVal) !== -1;
      el.classList.toggle("is-hidden", !show);
      if (show) shown++;
    });
    var inlineInput = host.querySelector(".inline-filter[data-filter-target='" + fGroup + "']");
    if (inlineInput && inlineInput.value.trim()) {
      applyInlineFilter(inlineInput);
    } else {
      var counter = host.querySelector("[data-filter-count='" + fGroup + "']");
      if (counter) counter.textContent = shown + " entradas";
    }
  }

  function applyInlineFilter(input) {
    var fGroup = input.getAttribute("data-filter-target");
    var host = input.closest(".view-panel") || document;
    var activePill = host.querySelector(".pill-btn.active[data-filter-group='" + fGroup + "']");
    var catVal = activePill ? activePill.getAttribute("data-filter") : "all";
    var q = input.value.trim().toLowerCase();
    var terms = q ? q.split(/\s+/).filter(Boolean) : [];
    var items = host.querySelectorAll("[data-filter-item='" + fGroup + "']");
    var shown = 0;
    items.forEach(function (el) {
      var cats = (el.getAttribute("data-cat") || "").split(/\s+/);
      var catOk = catVal === "all" || cats.indexOf(catVal) !== -1;
      var txt = el.textContent.toLowerCase();
      var txtOk = terms.length === 0 || terms.every(function (t) { return txt.indexOf(t) !== -1; });
      var show = catOk && txtOk;
      el.classList.toggle("is-hidden", !show);
      if (show) shown++;
    });
    var counter = host.querySelector("[data-filter-count='" + fGroup + "']");
    if (counter) counter.textContent = shown + " entradas";
  }

  document.querySelectorAll(".inline-filter[data-filter-target]").forEach(function (inp) {
    inp.addEventListener("input", function () { applyInlineFilter(inp); });
    applyInlineFilter(inp);
  });

  /* ==================== MOBILE SIDEBAR ==================== */
  var menuBtn = document.getElementById("btnMenu");
  if (menuBtn && sidebar) {
    menuBtn.addEventListener("click", function () {
      sidebar.classList.toggle("open");
    });
  }

  /* ==================== LIGHTBOX ==================== */
  var lb = document.getElementById("lightbox");
  var lbImg = document.getElementById("lightboxImg");
  var lbCap = document.getElementById("lightboxCap");
  var lbClose = document.getElementById("lightboxClose");

  function openLightbox(src, caption) {
    if (!lb || !lbImg) return;
    lbImg.src = src;
    if (lbCap) lbCap.textContent = caption;
    lb.classList.add("open");
  }

  function closeLightbox() {
    if (lb) lb.classList.remove("open");
  }

  if (lbClose) lbClose.addEventListener("click", closeLightbox);
  if (lb) lb.addEventListener("click", function (ev) { if (ev.target === lb) closeLightbox(); });

  /* ==================== GLOBAL SEARCH (CLEAN SNIPPETS + SHORTCUT) ==================== */
  var searchInput = document.getElementById("searchInput");
  var searchCount = document.getElementById("searchCount");
  var searchDropdown = document.getElementById("searchDropdown");
  var searchIndex = [];

  function cleanNodeText(node) {
    if (node.tagName === "TR") {
      return Array.prototype.map.call(node.querySelectorAll("td"), function (td) {
        return td.textContent.replace(/\s+/g, " ").trim();
      }).filter(Boolean).join(" · ");
    }
    var parts = [];
    node.querySelectorAll("h3, h4, .stat-pill, li, p").forEach(function (el) {
      var t = el.textContent.replace(/\s+/g, " ").trim();
      if (t) parts.push(t);
    });
    return (parts.length ? parts.join(" · ") : node.textContent.replace(/\s+/g, " ").trim());
  }

  function buildSearchIndex() {
    searchIndex = [];
    views.forEach(function (v) {
      var viewId = v.id.replace(/^view-/, "");
      var viewTitleEl = v.querySelector(".view-header h1, .hero h1");
      var viewTitle = viewTitleEl ? viewTitleEl.textContent.trim() : viewId;

      v.querySelectorAll("tbody tr").forEach(function (tr) {
        var firstCell = tr.querySelector("td");
        var label = firstCell ? firstCell.textContent.trim().replace(/\s+/g, " ").slice(0, 60) : viewTitle;
        var text = cleanNodeText(tr);
        if (text.length > 3) {
          searchIndex.push({ viewId: viewId, viewTitle: viewTitle, label: label, text: text, low: text.toLowerCase(), node: tr });
        }
      });

      v.querySelectorAll(".card, .calc-box").forEach(function (card) {
        var h = card.querySelector("h3, h4");
        var label = h ? h.textContent.trim().replace(/\s+/g, " ") : viewTitle;
        var text = cleanNodeText(card);
        if (text.length > 10) {
          searchIndex.push({ viewId: viewId, viewTitle: viewTitle, label: label, text: text, low: text.toLowerCase(), node: card });
        }
      });
    });
  }

  function closeSearchDropdown() {
    if (searchDropdown) searchDropdown.classList.remove("open");
  }

  function renderGlobalSearch() {
    if (!searchInput || !searchDropdown) return;
    var q = searchInput.value.trim().toLowerCase();
    if (!q) {
      searchDropdown.innerHTML = "";
      closeSearchDropdown();
      if (searchCount) searchCount.textContent = "";
      return;
    }
    var terms = q.split(/\s+/).filter(Boolean);
    var hits = [];
    for (var i = 0; i < searchIndex.length; i++) {
      var entry = searchIndex[i];
      if (terms.every(function (t) { return entry.low.indexOf(t) !== -1; })) {
        hits.push(entry);
        if (hits.length >= 20) break;
      }
    }
    if (searchCount) searchCount.textContent = hits.length + (hits.length === 20 ? "+" : "");
    searchDropdown.innerHTML = "";
    if (hits.length === 0) {
      var empty = document.createElement("div");
      empty.className = "search-empty";
      empty.textContent = "Sin coincidencias. Prueba: muki, cuy, forja, iridium, whitelist, settop.";
      searchDropdown.appendChild(empty);
    } else {
      hits.forEach(function (h) {
        var btn = document.createElement("button");
        btn.type = "button";
        btn.className = "search-hit";
        var idx = h.low.indexOf(terms[0]);
        var start = Math.max(0, idx - 24);
        var snip = (start > 0 ? "…" : "") + h.text.slice(start, start + 115) + (h.text.length > start + 115 ? "…" : "");

        var head = document.createElement("div");
        head.className = "search-hit-head";
        var titleSpan = document.createElement("span");
        titleSpan.textContent = h.label;
        var viewSpan = document.createElement("span");
        viewSpan.className = "search-hit-view";
        viewSpan.textContent = h.viewTitle;
        head.appendChild(titleSpan);
        head.appendChild(viewSpan);

        var snipDiv = document.createElement("div");
        snipDiv.className = "search-hit-snip";
        snipDiv.textContent = snip;

        btn.appendChild(head);
        btn.appendChild(snipDiv);
        btn.addEventListener("click", function () {
          closeSearchDropdown();
          showView(h.viewId, true, true);
          var viewEl = document.getElementById("view-" + h.viewId);
          // Reset filters inside target view if item is currently filtered out
          if (h.node.classList.contains("is-hidden") && viewEl) {
            var fg = h.node.getAttribute("data-filter-item");
            if (fg) {
              var allPill = viewEl.querySelector(".pill-btn[data-filter-group='" + fg + "'][data-filter='all']");
              if (allPill) allPill.click();
              var inp = viewEl.querySelector(".inline-filter[data-filter-target='" + fg + "']");
              if (inp) { inp.value = ""; applyInlineFilter(inp); }
            }
          }
          // Activate parent subtab panel if target sits inside one
          var subPanel = h.node.closest(".subtab-panel");
          if (subPanel && !subPanel.classList.contains("active")) {
            var grp = subPanel.getAttribute("data-subtab-group");
            var key = subPanel.getAttribute("data-subtab-panel");
            var tabBtn = document.querySelector("#view-" + h.viewId + " .subtab-btn[data-subtab-group='" + grp + "'][data-subtab='" + key + "']");
            if (tabBtn) tabBtn.click();
          }
          requestAnimationFrame(function () {
            setTimeout(function () {
              h.node.scrollIntoView({ behavior: "smooth", block: "center" });
              h.node.classList.remove("highlight-flash");
              void h.node.offsetWidth;
              h.node.classList.add("highlight-flash");
            }, 60);
          });
        });
        searchDropdown.appendChild(btn);
      });
    }
    searchDropdown.classList.add("open");
  }

  document.addEventListener("keydown", function (ev) {
    if (ev.key === "Escape") {
      closeLightbox();
      closeSearchDropdown();
      return;
    }
    if ((ev.key === "/" && !/INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName))
      || ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === "k")) {
      if (searchInput) {
        ev.preventDefault();
        searchInput.focus();
        searchInput.select();
      }
    }
  });

  if (searchInput) {
    buildSearchIndex();
    var sTimer = null;
    searchInput.addEventListener("input", function () {
      clearTimeout(sTimer);
      sTimer = setTimeout(renderGlobalSearch, 90);
    });
    searchInput.addEventListener("focus", function () {
      if (searchInput.value.trim()) renderGlobalSearch();
    });
    document.addEventListener("click", function (ev) {
      if (!ev.target.closest(".search-wrap")) closeSearchDropdown();
    });
  }

  /* ==================== PHONE SIMULATOR + MINECRAFT TOOLTIP ==================== */
  var phoneStage = document.getElementById("phoneSimStage");
  if (phoneStage) {
    var tooltip = document.getElementById("mcTooltip");
    var PHONE_APPS = [
      { slot: 2, name: "Perfil & Rango", left: "Abre /rangos", right: "—", desc: "Muestra rango/rama, saldo en S/, tiempo jugado, protección 4h/amuleto y resumen de oficios.", view: "progresion", preview: "/assets/gui/gui_rangos.png", previewLabel: "Vista de /rangos" },
      { slot: 4, name: "Crepy Bank", left: "Abre Crepy Bank", right: "—", desc: "Billetera digital: Yapear Soles con Dialog nativo, historial hora PET y acceso rápido a La Tinka (/tinka).", view: "economia", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Crepy Bank" },
      { slot: 6, name: "Buzón / Recompensas", left: "Abre /recompensas", right: "—", desc: "Contador de botín pendiente (Jefes, Mercado P2P, encargos, Ruleta y desbordes de inventario).", view: "bestiario", preview: "/assets/gui/gui_recompensas.png", previewLabel: "Vista de /recompensas" },
      { slot: 11, name: "Whasacraft", left: "Abre chats / chat en vivo", right: "Salir de chat en vivo", desc: "Mensajes privados persistentes (máx 180 chars). Shift+Izq.: historial. Comando rápido: /whasachat salir.", view: "comandos", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Whasacraft" },
      { slot: 12, name: "Contactos & Habla Pe", left: "Abre Contactos", right: "Abre muro Habla Pe", desc: "Agenda de jugadores conectados y muro social global con filtros #General, #Comercio, #Jefes y #Construccion.", view: "comandos", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Habla Pe" },
      { slot: 14, name: "Ubícate P (GPS)", left: "Activa GPS gratis (90s)", right: "Viaje Ender Drive al pin", desc: "Checkpoints oficiales (Spawn, Las Cucardas) y propios (Todo/Ciudad/Minas/Granjas). Shift+Izq.: ícono · Shift+Der.: borrar.", view: "comandos", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Ubícate P" },
      { slot: 15, name: "Ender Drive (TP)", left: "Warps (Spawn 15 / Rinc 50 / Cuc 500·200)", right: "TPA jugadores (45s, CD 10s)", desc: "Tarifa distancia: clamp(10+dist×0.06, 10, 100) S/ · entre mundos 120 S/. Warmup 5s quieto. 100% va a La Tinka.", view: "comandos", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Ender Drive" },
      { slot: 20, name: "Mercado P2P", left: "Abre /mercado", right: "Mis ventas y encargos", desc: "Comercio entre jugadores (2..7 órdenes), ofertas privadas y encargos con escrow. Comisión 8% / 12%.", view: "economia", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Mercado P2P" },
      { slot: 21, name: "Laboratorio Genético", left: "Abre Botánica (Agricultor Nv.1+)", right: "—", desc: "Cirugía Genética (máx 3 edits) y Cruce Genético de semillas. Si no tienes Agricultor Nv.1+, abre /jobs.", view: "botanica", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Laboratorio Genético" },
      { slot: 22, name: "Tienda Chicha", left: "Abre /tienda (Decor. / Constr.)", right: "Abre /vender (dinámico)", desc: "23 decorativos/utilidades y 39 packs ×16 de construcción. Venta diaria: tope 5,000 S/ con recuperación cada 24h.", view: "economia", preview: "/assets/gui/gui_tienda.png", previewLabel: "Vista de /tienda" },
      { slot: 24, name: "Ruleta / Pozo", left: "Abre /ruleta", right: "—", desc: "Apuestas 12:00–21:30 PET (mín. 200 S/), giro en vivo 22:00 PET. Ganador 95% + premio base (incluye Libros +1).", view: "progresion", preview: "", previewLabel: "" },
      { slot: 29, name: "Jobs & Herrero", left: "Abre /jobs", right: "—", desc: "6 trabajos legales y acceso a los 2 clandestinos (Choro y Asesino). Tope diario 6,000–12,000 S/.", view: "economia", preview: "/assets/gui/gui_jobs.png", previewLabel: "Vista de /jobs" },
      { slot: 30, name: "La Rinconada y Jefes", left: "Abre /boss", right: "—", desc: "Radar de Jefes Mayores, compra de Pase Minero (800 S/ · 720 S/ N2–N4 · gratis N5) y cuenta regresiva 6:00 AM PET.", view: "rinconada", preview: "/assets/gui/gui_bosses.png", previewLabel: "Vista de /boss" },
      { slot: 31, name: "Forja & Recetas", left: "Abre /forja (Herrero Nv.1+) o /recetas", right: "Abre /recetas", desc: "24 recetas exclusivas (armas, armaduras, Pico del Muki), 4 rarezas y 14 efectos de forja. También Shift+RC en Yunque.", view: "forja", preview: "", previewLabel: "" },
      { slot: 32, name: "Parcelas y Clanes", left: "Abre /parcelas", right: "—", desc: "Bloques WorldGuard (10×10 [11×11 real], 25×25, 50×50 [51×51 real]) con sync automático de BetterTeams.", view: "progresion", preview: "/assets/gui/gui_parcelas.png", previewLabel: "Vista de /parcelas" },
      { slot: 33, name: "Cosméticos 3D", left: "Abre /cosmeticos", right: "Alterna /particulas ajenas", desc: "5 sombreros 3D (gratis por rango) y 13 auras/alas/runas comprables con Soles. Anti-lag personal.", view: "progresion", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Cosméticos" },
      { slot: 38, name: "Mesa de Crafteo Portátil", left: "Abre mesa 3×3 (Rango N2+)", right: "Ver /rangos si bloqueado", desc: "Craftea desde cualquier lugar del mundo a partir de Rango N2 (Sinchi / Conde).", view: "progresion", preview: "", previewLabel: "" },
      { slot: 39, name: "Cofre de Ender", left: "Abre Ender Chest (150 S/)", right: "—", desc: "25% de la tarifa va a La Tinka. Totalmente GRATIS desde Rango N4 (Apu / Duque).", view: "progresion", preview: "", previewLabel: "" },
      { slot: 40, name: "Ajustes & Extras", left: "Abre Ajustes", right: "—", desc: "5 fondos (/fondo), HUD, notificaciones, modo angosto/ancho, y sub-apps: Cuadros/GIFs, Monturas y Cosméticos.", view: "menus", preview: "/assets/gui/gui_cel_app.png", previewLabel: "Sub-app Ajustes" },
      { slot: 42, name: "Guía Web & Wiki", left: "Abre Guía Web Interactiva (/guia)", right: "Abre Wiki in-game (9 capítulos)", desc: "Acceso directo desde el celular a esta guía web completa y a la Wiki rápida integrada.", view: "inicio", preview: "/assets/gui/gui_glosario.png", previewLabel: "Vista de /glosario" },
      { slot: 47, name: "◀ Atrás", left: "Regresa a la pantalla anterior", right: "—", desc: "Pila de navegación del celular.", view: "celular", preview: "", previewLabel: "" },
      { slot: 49, name: "⌂ Inicio", left: "Vuelve al Home del celular", right: "—", desc: "Siempre visible en el dock inferior.", view: "celular", preview: "", previewLabel: "" },
      { slot: 51, name: "✖ Cerrar", left: "Cierra el celular", right: "—", desc: "Cierra el menú del smartphone.", view: "celular", preview: "", previewLabel: "" }
    ];

    var detailTitle = document.getElementById("phoneAppTitle");
    var detailSlot = document.getElementById("phoneAppSlot");
    var detailLeft = document.getElementById("phoneAppLeft");
    var detailRight = document.getElementById("phoneAppRight");
    var detailDesc = document.getElementById("phoneAppDesc");
    var detailJump = document.getElementById("phoneAppJump");
    var previewWrap = document.getElementById("phoneLinkedPreview");
    var previewImg = document.getElementById("phoneLinkedImg");
    var previewLbl = document.getElementById("phoneLinkedLabel");
    var simImg = document.getElementById("phoneSimImg");

    function selectPhoneApp(app, btn) {
      phoneStage.querySelectorAll(".phone-hotspot").forEach(function (h) {
        h.classList.toggle("selected", h === btn);
      });
      detailTitle.textContent = app.name;
      detailSlot.textContent = "Slot " + app.slot;
      detailLeft.textContent = app.left;
      detailRight.textContent = app.right;
      detailDesc.textContent = app.desc;
      if (detailJump) {
        detailJump.setAttribute("data-view", app.view);
        detailJump.style.display = app.view === "celular" ? "none" : "inline-flex";
      }
      if (previewWrap && previewImg && previewLbl) {
        if (app.preview) {
          previewImg.src = app.preview;
          previewImg.setAttribute("data-lightbox", app.previewLabel + " (desde " + app.name + ")");
          previewLbl.textContent = app.previewLabel + " · clic para ampliar";
          previewWrap.style.display = "block";
        } else {
          previewWrap.style.display = "none";
        }
      }
    }

    function positionHotspots(cropX0, cropY0, cropW, cropH) {
      phoneStage.querySelectorAll(".phone-hotspot").forEach(function (hs) {
        var slot = parseInt(hs.getAttribute("data-slot"), 10);
        var row = Math.floor(slot / 9);
        var col = slot % 9;
        hs.style.left = (((8 + col * 18) - cropX0) / cropW) * 100 + "%";
        hs.style.top = (((18 + row * 18) - cropY0) / cropH) * 100 + "%";
        hs.style.width = (16 / cropW) * 100 + "%";
        hs.style.height = (16 / cropH) * 100 + "%";
      });
    }

    PHONE_APPS.forEach(function (app, idx) {
      var hs = document.createElement("button");
      hs.type = "button";
      hs.className = "phone-hotspot";
      hs.setAttribute("data-slot", String(app.slot));
      hs.setAttribute("aria-label", app.name);
      hs.addEventListener("click", function () { selectPhoneApp(app, hs); });
      hs.addEventListener("mouseenter", function () {
        if (!tooltip) return;
        tooltip.innerHTML = "";
        var st = document.createElement("strong");
        st.textContent = app.name;
        var sp = document.createElement("span");
        sp.textContent = "Izq: " + app.left;
        tooltip.appendChild(st);
        tooltip.appendChild(sp);
        tooltip.style.display = "block";
      });
      hs.addEventListener("mousemove", function (ev) {
        if (!tooltip) return;
        tooltip.style.left = (ev.clientX + 14) + "px";
        tooltip.style.top = (ev.clientY + 14) + "px";
      });
      hs.addEventListener("mouseleave", function () {
        if (tooltip) tooltip.style.display = "none";
      });
      phoneStage.appendChild(hs);
      if (idx === 0) selectPhoneApp(app, hs);
    });
    positionHotspots(0, 0, 176, 130);

    document.querySelectorAll("[data-phone-theme]").forEach(function (tBtn) {
      tBtn.addEventListener("click", function () {
        document.querySelectorAll("[data-phone-theme]").forEach(function (b) {
          b.classList.toggle("active", b === tBtn);
        });
        var src = tBtn.getAttribute("data-phone-theme");
        if (simImg) simImg.src = src;
        if (tBtn.getAttribute("data-narrow") === "1") {
          positionHotspots(36, 0, 104, 136);
        } else {
          positionHotspots(0, 0, 176, 130);
        }
      });
    });
  }

  /* ==================== BOSS HP CALCULATOR ==================== */
  var bossPlayers = document.getElementById("calcBossPlayers");
  if (bossPlayers) {
    var bossSelect = document.getElementById("calcBossType");
    var updateBoss = function () {
      var n = parseInt(bossPlayers.value, 10) || 1;
      var baseHp = parseFloat(bossSelect.value) || 450;
      var mult = 1 + 0.25 * Math.max(0, n - 2);
      var finalHp = Math.round(baseHp * mult);
      document.getElementById("calcBossPlayersOut").textContent = n + (n === 1 ? " jugador" : " jugadores");
      document.getElementById("calcBossMult").textContent = "×" + mult.toFixed(2);
      document.getElementById("calcBossHp").textContent = finalHp.toLocaleString("es-PE") + " HP";
      document.getElementById("calcBossLootMin").textContent = Math.ceil(finalHp * 0.08) + " daño (8%)";
      document.getElementById("calcBossCoreMin").textContent = Math.ceil(finalHp * 0.10) + " daño (10%)";
    };
    bossPlayers.addEventListener("input", updateBoss);
    bossSelect.addEventListener("change", updateBoss);
    updateBoss();
  }

  /* ==================== FORGE ODDS + REFORGE COST CALCULATOR ==================== */
  var forgeLvl = document.getElementById("calcForgeLvl");
  if (forgeLvl) {
    var forgeCat = document.getElementById("calcForgeCat");
    var updateForge = function () {
      var lvl = parseInt(forgeLvl.value, 10) || 1;
      var catPct = Math.min(30, parseFloat(forgeCat.value) || 0);
      var steps = Math.max(0, Math.min(9, lvl - 1));
      var unique = 0.5 + 0.5 * steps;
      var epic = 3.5 + 1.5 * steps;
      var rare = 18.0 + 2.5 * steps;
      var common = 100.0 - (rare + epic + unique);

      var shift = Math.min(catPct, Math.max(0, common - 5.0));
      common -= shift;
      rare += shift * 0.50;
      epic += shift * 0.35;
      unique += shift * 0.15;

      document.getElementById("calcForgeLvlOut").textContent = "Herrero Nv." + lvl;
      document.getElementById("barCommon").style.width = common.toFixed(1) + "%";
      document.getElementById("valCommon").textContent = common.toFixed(1) + "%";
      document.getElementById("barRare").style.width = rare.toFixed(1) + "%";
      document.getElementById("valRare").textContent = rare.toFixed(1) + "%";
      document.getElementById("barEpic").style.width = epic.toFixed(1) + "%";
      document.getElementById("valEpic").textContent = epic.toFixed(1) + "%";
      document.getElementById("barUnique").style.width = Math.min(100, unique).toFixed(1) + "%";
      document.getElementById("valUnique").textContent = unique.toFixed(1) + "%";
    };
    forgeLvl.addEventListener("input", updateForge);
    forgeCat.addEventListener("change", updateForge);
    updateForge();
  }

  var reforgeSelect = document.getElementById("calcReforgeItem");
  if (reforgeSelect) {
    var RECIPES = {
      frost_blade: { lvl: 2, cost: 900, mats: "Esp. Hierro + 4 Titanio + 4 Hielo Azul" },
      titanium_scythe: { lvl: 2, cost: 750, mats: "Esp. Hierro + 4 Titanio + 2 Palo" },
      cobalt_staff: { lvl: 5, cost: 2300, mats: "Esp. Diamante + 4 Cobalto + 3 Amatista + 2 Vara Blaze" },
      solar_blade: { lvl: 6, cost: 2600, mats: "Esp. Diamante + 4 Tungsteno + 4 Polvo Blaze + Azufre" },
      muki_pickaxe: { lvl: 7, cost: 4500, mats: "Pico Netherita + 4 Osmio + 3 Tungsteno + Corazón Muki" },
      tunche_scythe: { lvl: 9, cost: 7200, mats: "Esp. Netherita + 5 Iridio + 3 Osmio + Alma Tunche + Plantilla" },
      inti_relic_sword: { lvl: 10, cost: 7500, mats: "Esp. Netherita + 5 Iridio + 3 Osmio + Escama Amaru + Plantilla" },
      amaru_staff: { lvl: 10, cost: 7500, mats: "Esp. Netherita + 5 Iridio + 3 Osmio + Escama Amaru + Plantilla" },
      iridium_chest: { lvl: 9, cost: 7000, mats: "Pechera Netherita + 6 Iridio + 3 Osmio + Escama Amaru + Plantilla" }
    };
    var updateReforge = function () {
      var r = RECIPES[reforgeSelect.value] || RECIPES.frost_blade;
      var reforgeCost = Math.max(50, Math.round(r.cost * 0.4));
      document.getElementById("calcReforgeLvl").textContent = "Herrero Nv." + r.lvl;
      document.getElementById("calcReforgeBase").textContent = "S/ " + r.cost.toLocaleString("es-PE");
      document.getElementById("calcReforgeCost").textContent = "S/ " + reforgeCost.toLocaleString("es-PE");
      document.getElementById("calcReforgeMats").textContent = r.mats;
    };
    reforgeSelect.addEventListener("change", updateReforge);
    updateReforge();
  }

  /* ==================== BOTANY CROSS SIMULATOR ==================== */
  var botCross = document.getElementById("calcBotCross");
  if (botCross) {
    var CROSS_DATA = {
      none: { cost: "200 S/", pure: 5, hyb: 45, dom: 25, cur: 25, note: "Sin catalizador" },
      diamond: { cost: "300 S/", pure: 12, hyb: 50, dom: 23, cur: 15, note: "2× Diamante" },
      cobalt: { cost: "500 S/", pure: 18, hyb: 52, dom: 20, cur: 10, note: "2× Cobalto o Titanio" },
      netherite: { cost: "800 S/", pure: 28, hyb: 47, dom: 17, cur: 8, note: "1× Netherita" },
      osmium: { cost: "1,500 S/", pure: 38, hyb: 44, dom: 13, cur: 5, note: "1× Osmio" },
      iridium: { cost: "3,000 S/", pure: 50, hyb: 38, dom: 9, cur: 3, note: "1× Iridio (habilita 3.er positivo)" }
    };
    var updateCross = function () {
      var d = CROSS_DATA[botCross.value] || CROSS_DATA.none;
      document.getElementById("botCrossCost").textContent = d.cost + " · " + d.note;
      document.getElementById("barBotPure").style.width = d.pure + "%";
      document.getElementById("valBotPure").textContent = d.pure + "%";
      document.getElementById("barBotHyb").style.width = d.hyb + "%";
      document.getElementById("valBotHyb").textContent = d.hyb + "%";
      document.getElementById("barBotDom").style.width = d.dom + "%";
      document.getElementById("valBotDom").textContent = d.dom + "%";
      document.getElementById("barBotCur").style.width = d.cur + "%";
      document.getElementById("valBotCur").textContent = d.cur + "%";
    };
    botCross.addEventListener("change", updateCross);
    updateCross();
  }

  /* ==================== JOBS DAILY CAP CALCULATOR ==================== */
  var jobLvls = document.getElementById("calcJobLvls");
  if (jobLvls) {
    var updateJobs = function () {
      var lvls = parseInt(jobLvls.value, 10) || 0;
      var cap = Math.min(12000, 6000 + lvls * 100);
      document.getElementById("calcJobLvlsOut").textContent = lvls + " niveles";
      document.getElementById("calcJobCap").textContent = "S/ " + cap.toLocaleString("es-PE");
      document.getElementById("calcJobBonus").textContent = "+S/ " + Math.min(6000, lvls * 100).toLocaleString("es-PE");
    };
    jobLvls.addEventListener("input", updateJobs);
    updateJobs();
  }

  /* ==================== CUSTOMFRAMES COST CALCULATOR ==================== */
  var cfType = document.getElementById("calcCfType");
  if (cfType) {
    var cfW = document.getElementById("calcCfW");
    var cfH = document.getElementById("calcCfH");
    var updateCf = function () {
      var isGif = cfType.value === "gif";
      var maxW = isGif ? 4 : 6;
      var maxH = isGif ? 3 : 4;
      cfW.max = maxW;
      cfH.max = maxH;
      var w = Math.max(1, Math.min(maxW, parseInt(cfW.value, 10) || 1));
      var h = Math.max(1, Math.min(maxH, parseInt(cfH.value, 10) || 1));
      cfW.value = w;
      cfH.value = h;
      var rate = isGif ? 500 : 250;
      var total = w * h * rate;
      document.getElementById("calcCfTotal").textContent = "S/ " + total.toLocaleString("es-PE");
      document.getElementById("calcCfRefund").textContent = "S/ " + Math.round(total * 0.5).toLocaleString("es-PE");
      document.getElementById("calcCfMax").textContent = maxW + "×" + maxH + " máx.";
    };
    cfType.addEventListener("change", updateCf);
    cfW.addEventListener("input", updateCf);
    cfH.addEventListener("input", updateCf);
    updateCf();
  }
})();
