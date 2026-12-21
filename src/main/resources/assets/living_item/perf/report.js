(function () {
  'use strict';

  const report = JSON.parse(document.getElementById('perf-data').textContent || '{}');
  const snapshots = Array.isArray(report.snapshots) ? report.snapshots : [];
  let selected = snapshots.length - 1;

  const $ = (id) => document.getElementById(id);
  const esc = (value) => String(value == null ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');

  function fmtNanos(n) {
    if (n === null || n === undefined || !isFinite(Number(n))) return '—';
    n = Number(n);
    if (n < 1000) return n.toFixed(0) + ' ns';
    if (n < 1e6) return (n / 1e3).toFixed(1) + ' µs';
    if (n < 1e9) return (n / 1e6).toFixed(2) + ' ms';
    return (n / 1e9).toFixed(2) + ' s';
  }

  function fmtInt(n) {
    if (n === null || n === undefined || !isFinite(Number(n))) return '—';
    return Number(n).toLocaleString('zh-CN');
  }

  function fmtPercent(v) {
    if (v === null || v === undefined || !isFinite(Number(v))) return '—';
    return Number(v).toFixed(1) + '%';
  }

  function pad2(n) { return String(n).padStart(2, '0'); }

  function timeParts(ms) {
    const d = new Date(Number(ms));
    if (isNaN(d.getTime())) return { h: '--', m: '--', s: '--' };
    return { h: pad2(d.getHours()), m: pad2(d.getMinutes()), s: pad2(d.getSeconds()) };
  }

  function timeFull(ms) {
    const p = timeParts(ms);
    return p.h + ':' + p.m + ':' + p.s;
  }

  function timeShort(ms) {
    const p = timeParts(ms);
    return p.h + ':' + p.m;
  }

  function fullDateTime(ms) {
    const d = new Date(Number(ms));
    if (isNaN(d.getTime())) return '—';
    const p = timeParts(ms);
    return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate()) + ' ' + p.h + ':' + p.m + ':' + p.s;
  }

  function renderHeaderMeta() {
    $('generatedAt').textContent = '生成时间：' + fullDateTime(report.generatedAtMs);
    if (snapshots.length) {
      const first = snapshots[0].capturedAtMs;
      const last = snapshots[snapshots.length - 1].capturedAtMs;
      $('rangeInfo').textContent = '覆盖窗口：' + timeShort(first) + ' — ' + timeShort(last)
        + ' · 共 ' + snapshots.length + ' 个（最多保留 ' + (report.historyLimit || 60) + ' 个 60 秒窗口）';
    } else {
      $('rangeInfo').textContent = '暂无窗口数据';
    }
  }

  function renderPicker() {
    const el = $('windowPicker');
    el.innerHTML = snapshots.map((s, i) => {
      const cls = 'window-btn' + (i === selected ? ' active' : '');
      return '<button type="button" class="' + cls + '" data-index="' + i + '">'
        + esc(timeFull(s.capturedAtMs))
        + (s.partial ? '<em>进行中</em>' : '')
        + '</button>';
    }).join('');
    el.querySelectorAll('.window-btn').forEach((btn) => {
      btn.addEventListener('click', () => selectWindow(Number(btn.getAttribute('data-index'))));
    });
  }

  function renderCards() {
    const s = snapshots[selected];
    if (!s) return;
    const tpsText = Number(s.tps || 0).toFixed(1);
    const t = s.transfer || {};
    const c = s.cache || {};

    if (s.hasServerMspt) {
      $('serverAvg').textContent = fmtNanos(s.serverAvgNanos);
      $('serverSub').textContent = 'TPS ' + tpsText + ' · P99 ' + fmtNanos(s.serverP99Nanos)
        + ' · 最大 ' + fmtNanos(s.serverMaxNanos);
    } else {
      $('serverAvg').textContent = '—';
      $('serverSub').textContent = 'TPS ' + tpsText + ' · 等待服务端 MSPT 样本';
    }

    $('oursAvg').textContent = fmtNanos(s.oursAvgNanos);
    $('oursSub').textContent = '占服务端 ' + fmtPercent(s.oursSharePercent)
      + ' · P99 ' + fmtNanos(s.oursP99Nanos) + ' · 最大 ' + fmtNanos(s.oursMaxNanos);

    const callsPerTick = s.ticks > 0 ? (s.containerCalls / s.ticks) : null;
    $('containerCallsPerTick').textContent = callsPerTick === null ? '—' : callsPerTick.toFixed(1) + ' 次/拍';
    $('containerSub').textContent = '单次平均 ' + fmtNanos(s.containerAvgNanos)
      + ' · P99 ' + fmtNanos(s.containerP99Nanos) + ' · 最大 ' + fmtNanos(s.containerMaxNanos)
      + ' · 超5ms ' + fmtInt(s.containerOver5ms) + ' 次';

    const transferTotal = (t.success || 0) + (t.fail || 0);
    if (transferTotal > 0) {
      $('transferRate').textContent = fmtPercent(t.successRate);
      $('transferSub').textContent = '搬运 ' + fmtInt(t.moved) + ' 件 · ' + fmtInt(t.batches)
        + ' 批 · 平均每批 ' + (t.batches > 0 ? Number(t.avgBatch || 0).toFixed(1) : '—') + ' 件';
    } else {
      $('transferRate').textContent = '—';
      $('transferSub').textContent = '本窗口没有传输调用';
    }

    $('cacheSize').textContent = fmtInt(c.currentSize) + ' 区块';
    const snapshotTotal = (c.snapshotRebuilds || 0) + (c.snapshotHits || 0);
    const hitRate = snapshotTotal > 0 ? c.snapshotHits * 100 / snapshotTotal : null;
    const idleRate = s.containerCalls > 0 ? c.idleSkips * 100 / s.containerCalls : null;
    $('cacheSub').textContent = '快照命中 ' + fmtPercent(hitRate)
      + ' · 静息跳过 ' + fmtPercent(idleRate) + ' · 自清 ' + fmtInt(c.selfCleanRemoves);

    $('discoveryMain').textContent = '命中 ' + fmtInt(c.discoveryHits) + ' · 判空 ' + fmtInt(c.discoveryNoContainer);
    $('discoverySub').textContent = '入队 ' + fmtInt(c.discoveryEnqueued)
      + ' · 未就绪重试 ' + fmtInt(c.discoveryPendingRetries);
  }

  function niceMax(value) {
    if (!(value > 0)) return 1;
    const exp = Math.floor(Math.log10(value));
    const fraction = value / Math.pow(10, exp);
    let nice = 10;
    if (fraction <= 1) nice = 1;
    else if (fraction <= 2) nice = 2;
    else if (fraction <= 5) nice = 5;
    return nice * Math.pow(10, exp);
  }

  function renderLegend(elId, series) {
    const el = $(elId);
    el.innerHTML = series.map((sr) =>
      '<span class="legend-item"><span class="legend-dot" style="background:' + sr.color + '"></span>'
      + esc(sr.label) + '</span>'
    ).join('');
  }

  function renderLineChart(elId, legendId, series, opts) {
    renderLegend(legendId, series);
    const el = $(elId);
    if (!snapshots.length) {
      el.innerHTML = '<div class="chart-empty">暂无数据</div>';
      return;
    }

    const W = 680;
    const H = 190;
    const pad = { l: 64, r: 16, t: 14, b: 28 };
    const plotW = W - pad.l - pad.r;
    const plotH = H - pad.t - pad.b;

    let maxVal = 0;
    snapshots.forEach((s) => series.forEach((sr) => {
      const v = sr.value(s);
      if (typeof v === 'number' && isFinite(v) && v > maxVal) maxVal = v;
    }));
    const yMax = niceMax(maxVal);
    const xAt = (i) => snapshots.length === 1
      ? pad.l + plotW / 2
      : pad.l + plotW * i / (snapshots.length - 1);
    const yAt = (v) => pad.t + plotH * (1 - Math.max(0, Math.min(yMax, v)) / yMax);

    let svg = '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="'
      + esc(opts.ariaLabel || '趋势图') + '">';

    const ticks = 4;
    for (let i = 0; i <= ticks; i++) {
      const val = yMax * i / ticks;
      const y = yAt(val);
      svg += '<line x1="' + pad.l + '" y1="' + y.toFixed(1) + '" x2="' + (W - pad.r)
        + '" y2="' + y.toFixed(1) + '" stroke="#e7edf5" stroke-width="1"/>';
      svg += '<text x="' + (pad.l - 8) + '" y="' + (y + 4).toFixed(1)
        + '" text-anchor="end" class="axis-label">' + esc(opts.format(val)) + '</text>';
    }

    const xIdx = snapshots.length <= 1 ? [0]
      : Array.from(new Set([0, Math.floor((snapshots.length - 1) / 2), snapshots.length - 1]));
    xIdx.forEach((i) => {
      const s = snapshots[i];
      const anchor = i === 0 ? 'start' : (i === snapshots.length - 1 ? 'end' : 'middle');
      const label = opts.xLabel ? opts.xLabel(s) : timeShort(s.capturedAtMs);
      svg += '<text x="' + xAt(i).toFixed(1) + '" y="' + (H - 8) + '" text-anchor="' + anchor
        + '" class="axis-label">' + esc(label) + '</text>';
    });

    if (selected >= 0 && selected < snapshots.length) {
      const x = xAt(selected);
      svg += '<line x1="' + x.toFixed(1) + '" y1="' + pad.t + '" x2="' + x.toFixed(1)
        + '" y2="' + (H - pad.b) + '" stroke="#94a3b8" stroke-dasharray="3 3" stroke-width="1"/>';
    }

    series.forEach((sr) => {
      const segments = [];
      let current = [];
      snapshots.forEach((s, i) => {
        const v = sr.value(s);
        if (typeof v === 'number' && isFinite(v)) {
          current.push([xAt(i), yAt(v), i]);
        } else if (current.length) {
          segments.push(current);
          current = [];
        }
      });
      if (current.length) segments.push(current);

      segments.forEach((seg) => {
        if (seg.length === 1) {
          svg += '<circle cx="' + seg[0][0].toFixed(1) + '" cy="' + seg[0][1].toFixed(1)
            + '" r="3" fill="' + sr.color + '"/>';
          return;
        }
        const d = seg.map((p, idx) => (idx === 0 ? 'M' : 'L') + p[0].toFixed(1) + ' ' + p[1].toFixed(1)).join(' ');
        svg += '<path d="' + d + '" fill="none" stroke="' + sr.color
          + '" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/>';
      });

      snapshots.forEach((s, i) => {
        const v = sr.value(s);
        if (typeof v !== 'number' || !isFinite(v)) return;
        const cx = xAt(i);
        const cy = yAt(v);
        const r = i === selected ? 4 : 2.4;
        const tip = timeFull(s.capturedAtMs) + ' · ' + sr.label + ': ' + opts.format(v);
        svg += '<circle cx="' + cx.toFixed(1) + '" cy="' + cy.toFixed(1) + '" r="' + r
          + '" fill="' + sr.color + '" stroke="#fff" stroke-width="1.2"><title>' + esc(tip)
          + '</title></circle>';
      });
    });

    svg += '</svg>';
    el.innerHTML = svg;
    const svgEl = el.querySelector('svg');
    if (svgEl) {
      svgEl.addEventListener('click', (ev) => {
        if (!snapshots.length) return;
        const rect = svgEl.getBoundingClientRect();
        if (!rect.width) return;
        const vx = (ev.clientX - rect.left) / rect.width * W;
        if (snapshots.length === 1) {
          selectWindow(0);
          return;
        }
        const ratio = Math.max(0, Math.min(1, (vx - pad.l) / plotW));
        selectWindow(Math.round(ratio * (snapshots.length - 1)));
      });
    }
  }

  function renderCharts() {
    renderLineChart('chartLoad', 'legendLoad', [
      { label: '服务端平均 MSPT', color: '#2563eb', value: (s) => s.hasServerMspt ? s.serverAvgNanos : null },
      { label: '本模组每拍平均', color: '#0e9f9a', value: (s) => s.oursAvgNanos }
    ], {
      format: fmtNanos,
      ariaLabel: '服务端与本模组每拍平均耗时趋势'
    });

    renderLineChart('chartOurs', 'legendOurs', [
      { label: '本模组平均', color: '#2563eb', value: (s) => s.oursAvgNanos },
      { label: 'P99', color: '#d97706', value: (s) => s.oursP99Nanos },
      { label: '最大', color: '#dc2626', value: (s) => s.oursMaxNanos }
    ], {
      format: fmtNanos,
      ariaLabel: '本模组平均、P99、最大每拍耗时趋势'
    });

    renderLineChart('chartContainer', 'legendContainer', [
      { label: '容器调用/拍', color: '#7c3aed', value: (s) => s.ticks > 0 ? s.containerCalls / s.ticks : 0 }
    ], {
      format: (v) => Number(v).toFixed(1) + ' 次/拍',
      ariaLabel: '容器每拍调用量趋势'
    });

    renderLineChart('chartTransfer', 'legendTransfer', [
      { label: '搬运件数/窗口', color: '#16a34a', value: (s) => s.transfer ? s.transfer.moved : 0 }
    ], {
      format: (v) => fmtInt(Math.round(v)) + ' 件',
      ariaLabel: '活漏斗传输搬运量趋势'
    });

    renderLineChart('chartDiscovery', 'legendDiscovery', [
      { label: '入队', color: '#2563eb', value: (s) => s.cache ? s.cache.discoveryEnqueued : 0 },
      { label: '未就绪重试', color: '#d97706', value: (s) => s.cache ? s.cache.discoveryPendingRetries : 0 },
      { label: '命中容器', color: '#16a34a', value: (s) => s.cache ? s.cache.discoveryHits : 0 },
      { label: '判定无容器', color: '#64748b', value: (s) => s.cache ? s.cache.discoveryNoContainer : 0 }
    ], {
      format: (v) => fmtInt(Math.round(v)) + ' 次',
      ariaLabel: '容器发现活动趋势'
    });
  }

  function renderBars(elId, items, opts) {
    const el = $(elId);
    if (!items || !items.length) {
      el.innerHTML = '<div class="empty-note">' + esc(opts.emptyText || '本窗口没有数据') + '</div>';
      return;
    }
    let max = 0;
    items.forEach((it) => {
      const v = Number(opts.value(it));
      if (isFinite(v) && v > max) max = v;
    });
    if (!(max > 0)) max = 1;

    el.innerHTML = items.map((it) => {
      const raw = Number(opts.value(it));
      const value = isFinite(raw) ? raw : 0;
      const width = value > 0 ? Math.max(1.5, Math.min(100, value / max * 100)) : 0;
      const tip = opts.title ? opts.title(it) : '';
      const sub = opts.sub ? '<small>' + esc(opts.sub(it)) + '</small>' : '';
      return '<div class="bar-row"' + (tip ? ' title="' + esc(tip) + '"' : '') + '>'
        + '<div class="bar-label">' + esc(opts.label(it)) + '</div>'
        + '<div class="bar-track"><div class="bar-fill" style="width:' + width.toFixed(1)
        + '%;background:' + (opts.color || 'var(--accent)') + '"></div></div>'
        + '<div class="bar-value">' + esc(opts.display(it)) + sub + '</div>'
        + '</div>';
    }).join('');
  }

  function renderTable(elId, columns, rows, emptyText) {
    const el = $(elId);
    if (!rows || !rows.length) {
      el.innerHTML = '<div class="empty-note">' + esc(emptyText || '本窗口没有数据') + '</div>';
      return;
    }
    const head = columns.map((c) => '<th' + (c.num ? ' class="num"' : '') + '>' + esc(c.label) + '</th>').join('');
    const body = rows.map((row) => '<tr>' + columns.map((c) => {
      const value = c.render(row);
      return '<td' + (c.num ? ' class="num"' : '') + (c.title ? ' title="' + esc(value) + '"' : '')
        + '>' + esc(value) + '</td>';
    }).join('') + '</tr>').join('');
    el.innerHTML = '<table class="data-table"><thead><tr>' + head + '</tr></thead><tbody>' + body + '</tbody></table>';
  }

  function renderDetails() {
    const s = snapshots[selected];
    if (!s) return;

    const kind = s.partial ? '进行中窗口（未结算）' : '已结算窗口';
    $('windowLabel').textContent = kind + ' · 结束于 ' + timeFull(s.capturedAtMs)
      + ' · 覆盖 ' + (Number(s.windowMs) / 1000).toFixed(1) + ' 秒 · ' + fmtInt(s.ticks) + ' ticks';

    renderBars('tickPhases', s.tickPhases, {
      label: (it) => it.name,
      value: (it) => it.avgNanos,
      display: (it) => fmtNanos(it.avgNanos) + ' / 拍',
      sub: (it) => '单拍最大 ' + fmtNanos(it.maxNanos),
      title: (it) => it.name + '：每拍平均 ' + fmtNanos(it.avgNanos) + '，单拍最大 ' + fmtNanos(it.maxNanos),
      color: 'var(--accent)',
      emptyText: '本窗口没有顶层阶段记录'
    });

    renderBars('containerPhases', s.containerPhases, {
      label: (it) => it.name,
      value: (it) => it.avgNanos,
      display: (it) => fmtNanos(it.avgNanos),
      sub: (it) => '调用 ' + fmtInt(it.calls) + ' 次 · 最大 ' + fmtNanos(it.maxNanos),
      title: (it) => it.name + '：单次平均 ' + fmtNanos(it.avgNanos) + '，调用 ' + it.calls + ' 次',
      color: 'var(--teal)',
      emptyText: '本窗口没有容器处理记录'
    });

    const timingColumns = [
      { label: '功能 ID', render: (r) => r.name, title: true },
      { label: '调用次数', num: true, render: (r) => fmtInt(r.calls) },
      { label: '平均', num: true, render: (r) => fmtNanos(r.avgNanos) },
      { label: '最大', num: true, render: (r) => fmtNanos(r.maxNanos) },
      { label: '合计', num: true, render: (r) => fmtNanos(r.totalNanos) }
    ];
    renderTable('functionTable', timingColumns, s.functionTimings, '本窗口没有功能耗时记录');

    const dataColumns = [
      { label: '容器数据 ID', render: (r) => r.name, title: true },
      { label: '调用次数', num: true, render: (r) => fmtInt(r.calls) },
      { label: '平均', num: true, render: (r) => fmtNanos(r.avgNanos) },
      { label: '最大', num: true, render: (r) => fmtNanos(r.maxNanos) },
      { label: '合计', num: true, render: (r) => fmtNanos(r.totalNanos) }
    ];
    renderTable('containerDataTable', dataColumns, s.containerDataTimings, '本窗口没有容器级数据耗时记录');

    const slowCount = s.slowContainers ? s.slowContainers.length : 0;
    if (s.containerTrackedCount > 0) {
      $('slowContainersHint').textContent = '本窗口共 ' + fmtInt(s.containerTrackedCount) + ' 个容器参与处理，显示累计耗时最高的前 '
        + fmtInt(slowCount) + ' 个；单次超 5ms 共 ' + fmtInt(s.containerOver5ms) + ' 次';
    } else {
      $('slowContainersHint').textContent = '本窗口没有容器处理记录';
    }
    const slowColumns = [
      { label: '容器缓存键', render: (r) => r.name, title: true },
      { label: '调用次数', num: true, render: (r) => fmtInt(r.calls) },
      { label: '平均', num: true, render: (r) => fmtNanos(r.avgNanos) },
      { label: '最大', num: true, render: (r) => fmtNanos(r.maxNanos) },
      { label: '合计', num: true, render: (r) => fmtNanos(r.totalNanos) }
    ];
    renderTable('slowContainerTable', slowColumns, s.slowContainers, '本窗口没有慢容器记录');

    const reasons = s.transfer && s.transfer.reasons ? s.transfer.reasons : [];
    renderBars('transferReasons', reasons, {
      label: (it) => it.name,
      value: (it) => it.count,
      display: (it) => fmtInt(it.count) + ' 次',
      title: (it) => it.name + '：' + fmtInt(it.count) + ' 次',
      color: 'var(--green)',
      emptyText: '本窗口没有传输调用记录'
    });

    if (s.livingItems && s.livingItems.length) {
      $('livingItems').innerHTML = s.livingItems.map((it) =>
        '<span class="chip"><b>' + esc(it.name) + '</b>' + fmtInt(it.count) + ' 槽</span>'
      ).join('');
    } else {
      $('livingItems').innerHTML = '<div class="empty-note">本窗口没有活物品槽位记录</div>';
    }

    const c = s.cache || {};
    const x = s.tnt || {};
    const snapshotTotal = (c.snapshotRebuilds || 0) + (c.snapshotHits || 0);
    const hitRate = snapshotTotal > 0 ? c.snapshotHits * 100 / snapshotTotal : null;
    const idleRate = s.containerCalls > 0 ? c.idleSkips * 100 / s.containerCalls : null;
    const stats = [
      ['窗口时长', (Number(s.windowMs) / 1000).toFixed(1) + ' 秒'],
      ['TPS（窗口）', Number(s.tps || 0).toFixed(2)],
      ['缓存区块数', fmtInt(c.currentSize)],
      ['自清理移除', fmtInt(c.selfCleanRemoves)],
      ['快照重建 / 命中', fmtInt(c.snapshotRebuilds) + ' / ' + fmtInt(c.snapshotHits)],
      ['快照命中率', fmtPercent(hitRate)],
      ['静息快路径跳过', fmtInt(c.idleSkips) + ' 次（' + fmtPercent(idleRate) + '）'],
      ['容器单次超 5ms', fmtInt(s.containerOver5ms) + ' 次']
    ];
    if (x.applications > 0) {
      stats.push(['SUPER 应用次数', fmtInt(x.applications)]);
      stats.push(['SUPER 改内容 / 仅元数据 / 仅高度图', fmtInt(x.contentChanged) + ' / ' + fmtInt(x.metadataOnly) + ' / ' + fmtInt(x.heightmapOnly)]);
      stats.push(['SUPER 无操作', fmtInt(x.noOp)]);
      stats.push(['待炸 BE 清理', fmtInt(x.pendingBlockEntitiesCleared)]);
      stats.push(['跳过区块包', fmtInt(x.skippedChunkPackets)]);
      stats.push(['跳过光照刷新', fmtInt(x.skippedLightRefreshes)]);
    } else {
      stats.push(['SUPER 爆炸', '本窗口无记录']);
    }
    $('otherStats').innerHTML = stats.map((pair) =>
      '<div class="stat-item"><div class="stat-label">' + esc(pair[0])
      + '</div><div class="stat-value">' + esc(pair[1]) + '</div></div>'
    ).join('');
  }

  function selectWindow(index) {
    if (index < 0 || index >= snapshots.length) return;
    if (index === selected) return;
    selected = index;
    renderPicker();
    renderCards();
    renderCharts();
    renderDetails();
  }

  function jsonText() {
    return JSON.stringify(report, null, 2);
  }

  function flashButton(btn, text) {
    if (!btn) return;
    const old = btn.textContent;
    btn.textContent = text;
    window.setTimeout(() => { btn.textContent = old; }, 1500);
  }

  function fallbackCopy(text) {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.top = '-1000px';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand('copy'); } catch (e) { /* 忽略：文件协议下可能不可用 */ }
    ta.remove();
  }

  function bindActions() {
    const copyBtn = $('copyJson');
    const downloadBtn = $('downloadJson');
    if (copyBtn) {
      copyBtn.addEventListener('click', () => {
        const text = jsonText();
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(text).then(
            () => flashButton(copyBtn, '已复制'),
            () => { fallbackCopy(text); flashButton(copyBtn, '已复制'); }
          );
        } else {
          fallbackCopy(text);
          flashButton(copyBtn, '已复制');
        }
      });
    }
    if (downloadBtn) {
      downloadBtn.addEventListener('click', () => {
        const blob = new Blob([jsonText()], { type: 'application/json;charset=utf-8' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = 'livingitem-perf-data.json';
        document.body.appendChild(a);
        a.click();
        a.remove();
        window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      });
    }
  }

  function init() {
    renderHeaderMeta();
    bindActions();
    if (!snapshots.length) {
      $('emptyState').classList.remove('hidden');
      $('content').classList.add('hidden');
      return;
    }
    if (selected < 0 || selected >= snapshots.length) selected = snapshots.length - 1;
    renderPicker();
    renderCards();
    renderCharts();
    renderDetails();
  }

  init();
})();