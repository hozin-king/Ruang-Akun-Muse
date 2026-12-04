package com.ruangakun.app.web

/**
 * Script yang disuntikkan HANYA ke origin muse.ai. Deteksi tombol Stop dan
 * kolom ketik bersifat best-effort: struktur halaman bisa berubah.
 */
object WebScripts {
    const val BRIDGE = "RuangBridge"

    val DOCUMENT_START = """
        (function () {
          if (window.top !== window || window.__ruang) return;
          window.__ruang = true;
          function send(data) {
            try { window.RuangBridge.postMessage(JSON.stringify(data)); } catch (e) {}
          }

          // Enter = baris baru
          document.addEventListener('keydown', function (e) {
            if (e.key !== 'Enter' || e.isComposing || e.shiftKey || e.ctrlKey || e.metaKey || e.altKey) return;
            var el = e.target;
            if (!el) return;
            var area = el.tagName === 'TEXTAREA';
            if (!area && !el.isContentEditable) return;
            e.preventDefault();
            e.stopImmediatePropagation();
            if (area) document.execCommand('insertText', false, '\n');
            else document.execCommand('insertLineBreak');
          }, true);

          // Download blob: dan data:
          var MAX = 40 * 1024 * 1024;
          window.__ruangFetch = function (url, name) {
            fetch(url).then(function (r) { return r.blob(); }).then(function (blob) {
              if (blob.size > MAX) { send({ type: 'error', message: 'File lebih dari 40 MB' }); return; }
              var reader = new FileReader();
              reader.onload = function () {
                send({ type: 'file', name: name || 'download', mime: blob.type,
                       data: String(reader.result).split(',')[1] || '' });
              };
              reader.onerror = function () { send({ type: 'error', message: 'Gagal membaca file' }); };
              reader.readAsDataURL(blob);
            }).catch(function () { send({ type: 'error', message: 'Gagal mengambil file' }); });
          };
          document.addEventListener('click', function (e) {
            var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
            if (!a || !/^(blob|data):/.test(a.href)) return;
            e.preventDefault();
            e.stopImmediatePropagation();
            window.__ruangFetch(a.href, a.getAttribute('download'));
          }, true);

          // Jawaban selesai: tombol Stop pernah ada, lalu hilang.
          // MutationObserver: deteksi instan saat tombol muncul/hilang,
          // tanpa polling tiap detik. Debounce 2 detik: tombol yang sempat
          // hilang sesaat saat halaman re-render tidak langsung dianggap selesai.
          var busy = false, goneTimer = null;
          function checkStop() {
            var stop = document.querySelector(
              'button[aria-label*="stop" i], button[aria-label*="berhenti" i]');
            if (stop) {
              if (goneTimer) { clearTimeout(goneTimer); goneTimer = null; }
              if (!busy) { busy = true; send({ type: 'busy' }); }
            } else if (busy && !goneTimer) {
              goneTimer = setTimeout(function () {
                goneTimer = null;
                busy = false;
                send({ type: 'done' });
              }, 2000);
            }
          }
          new MutationObserver(checkStop).observe(document, {
            childList: true, subtree: true,
            attributes: true, attributeFilter: ['aria-label']
          });
          checkStop();
        })();
    """.trimIndent()
}
