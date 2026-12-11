/*
 * Live updates for the public website. Every 10 seconds the page asks /api/public/passports whether any passport
 * was added or got a new version (an ETag makes the answer tiny when nothing changed). When something changed, the
 * page fetches itself again and swaps the parts marked data-live, so the reader never has to reload.
 * Without JavaScript every page still works; it just does not refresh itself.
 */
(function () {
    'use strict';
    var POLL_MS = 10000;
    var signature = null;
    var failures = 0;

    function $all(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }

    function setStatus(ok) {
        $all('[data-live-status]').forEach(function (el) {
            el.classList.toggle('off', !ok);
            el.querySelector('span').textContent = ok ? 'Live' : 'Reconnecting…';
            el.title = ok ? 'This page updates by itself' : 'Connection lost, retrying';
        });
    }

    function relativeTimes(root) {
        $all('time[data-ago]', root).forEach(function (t) {
            var d = new Date(t.getAttribute('datetime'));
            if (isNaN(d)) { return; }
            var s = Math.max(0, Math.round((Date.now() - d.getTime()) / 1000));
            t.textContent = s < 45 ? 'just now'
                : s < 3600 ? Math.round(s / 60) + ' min ago'
                : s < 86400 ? Math.round(s / 3600) + ' h ago'
                : d.toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
            t.title = d.toLocaleString();
        });
    }

    var toastTimer;
    function toast(text) {
        var el = document.querySelector('.toast');
        if (!el) {
            el = document.createElement('div');
            el.className = 'toast';
            el.setAttribute('role', 'status');
            document.body.appendChild(el);
        }
        el.textContent = text;
        el.classList.add('show');
        clearTimeout(toastTimer);
        toastTimer = setTimeout(function () { el.classList.remove('show'); }, 5000);
    }

    function cardVersions() {
        var m = {};
        $all('[data-key]').forEach(function (c) { m[c.getAttribute('data-key')] = c.getAttribute('data-version'); });
        return m;
    }

    function signatureOf(list) {
        return list.map(function (p) { return p.key + ':' + p.version; }).sort().join(',');
    }

    function describe(before, after) {
        var added = 0, updated = 0;
        after.forEach(function (p) {
            if (!(p.key in before)) { added++; } else if (String(before[p.key]) !== String(p.version)) { updated++; }
        });
        var parts = [];
        if (added) { parts.push(added + ' new passport' + (added > 1 ? 's' : '')); }
        if (updated) { parts.push(updated + ' passport' + (updated > 1 ? 's' : '') + ' updated'); }
        return parts.length ? parts.join(', ') : 'Passports updated';
    }

    function refresh(list, previous) {
        var before = cardVersions();
        return fetch(location.href, { cache: 'no-cache', headers: { 'Accept': 'text/html' } })
            .then(function (r) { if (!r.ok) { throw new Error(r.status); } return r.text(); })
            .then(function (html) {
                var doc = new DOMParser().parseFromString(html, 'text/html');
                $all('[data-live]').forEach(function (el) {
                    var fresh = doc.getElementById(el.id);
                    if (fresh) { el.innerHTML = fresh.innerHTML; }
                });
                relativeTimes(document);
                $all('[data-key]').forEach(function (c) {
                    var k = c.getAttribute('data-key');
                    if (!(k in before) || before[k] !== c.getAttribute('data-version')) {
                        c.classList.add('flash');
                        var b = c.querySelector('[data-flag]');
                        if (b) { b.hidden = false; b.textContent = (k in before) ? 'Updated' : 'New'; }
                    }
                });
                applyFilter();
                var passport = document.querySelector('[data-passport-version]');
                var mine = passport && list.filter(function (p) { return p.key === passport.getAttribute('data-passport-key'); })[0];
                var prevMine = passport && previous && previous[passport.getAttribute('data-passport-key')];
                if (mine && prevMine !== undefined && String(prevMine) !== String(mine.version)) {
                    toast('This passport was updated to version ' + mine.version);
                } else {
                    toast(describe(before, list));
                }
            });
    }

    var lastList = null;
    function poll() {
        if (document.hidden) { return; }
        fetch('/api/public/passports', { cache: 'no-cache', headers: { 'Accept': 'application/json' } })
            .then(function (r) { if (!r.ok) { throw new Error(r.status); } return r.json(); })
            .then(function (list) {
                failures = 0;
                setStatus(true);
                var s = signatureOf(list);
                var previous = null;
                if (lastList) {
                    previous = {};
                    lastList.forEach(function (p) { previous[p.key] = p.version; });
                }
                var changed = signature !== null && s !== signature;
                signature = s;
                lastList = list;
                if (changed) { return refresh(list, previous); }
            })
            .catch(function () {
                failures++;
                if (failures > 1) { setStatus(false); }
            });
    }

    /* search box and brand chips on the catalogue pages */
    function applyFilter() {
        var box = document.querySelector('[data-search]');
        var q = box ? box.value.trim().toLowerCase() : '';
        var shown = 0;
        $all('[data-key]').forEach(function (c) {
            var hit = !q || c.textContent.toLowerCase().indexOf(q) >= 0;
            c.hidden = !hit;
            if (hit) { shown++; }
        });
        var none = document.querySelector('[data-no-results]');
        if (none) { none.hidden = shown > 0 || !q; }
    }

    document.addEventListener('DOMContentLoaded', function () {
        relativeTimes(document);
        var box = document.querySelector('[data-search]');
        if (box) { box.addEventListener('input', applyFilter); }
        /* close the brands menu when clicking elsewhere */
        document.addEventListener('click', function (e) {
            $all('details[data-menu][open]').forEach(function (d) { if (!d.contains(e.target)) { d.open = false; } });
        });
        poll();
        setInterval(poll, POLL_MS);
        setInterval(function () { relativeTimes(document); }, 30000);
        document.addEventListener('visibilitychange', function () { if (!document.hidden) { poll(); } });
    });
})();
