(function () {
  'use strict';

  const report = JSON.parse(document.getElementById('perf-data').textContent || '{}');
  const snapshots = Array.isArray(report.snapshots) ? report.snapshots : [];
  const domainCatalog = Array.isArray(report.domainCatalog) ? report.domainCatalog : [];
  const functionDomainMap = {};
  domainCatalog.forEach((d) => (d.functions || []).forEach((f) => { functionDomainMap[f] = d.id; }));
  let selected = snapshots.length - 1;
  let selectedDomainId = null;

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
      const partialCount = snapshots.filter((s) => s.partial).length;
      let range = '覆盖窗口：' + timeShort(first) + ' — ' + timeShort(last)
        + ' · 共 ' + snapshots.length + ' 个窗口';
      if (partialCount > 0) range += '（含 ' + partialCount + ' 个进行中）';
      range += ' · 已结算最多保留 ' + (report.historyLimit || 60) + ' 个 60 秒窗口';
      $('rangeInfo').textContent = range;
    } else {
      $('rangeInfo').textContent = '暂无窗口数据';
    }
    const ctx = report.captureContext;
    const ctxEl = $('captureContext');
    if (ctx && ctxEl) {
      const flags = ctx.flags || {};
      const flagText = [
        ['perf.detail', flags.perfDetail],
        ['discovery', flags.debugDiscovery],
        ['stress', flags.debugStress],
        ['sensing', flags.debugSensing]
      ].map(([name, on]) => name + (on ? '=开' : '=关')).join(' · ');
      ctxEl.textContent = '采集上下文：已结算 ' + fmtInt(ctx.settledWindows || 0) + ' 窗 · 进行中 '
        + fmtInt(ctx.inProgressWindows || 0) + ' 窗 · 开关 ' + flagText;
      ctxEl.title = '诊断开关取导出报告时进程上的 JVM 系统属性；只有开启对应开关才会产生明细日志。';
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
    const active = el.querySelector('.window-btn.active');
    if (active) {
      const box = el.getBoundingClientRect();
      const btn = active.getBoundingClientRect();
      if (btn.left < box.left || btn.right > box.right) {
        el.scrollLeft += (btn.left - box.left) - (box.width - btn.width) / 2;
      }
    }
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
    const times = snapshots.map((s) => Number(s.capturedAtMs));
    const firstT = times[0];
    const lastT = times[times.length - 1];
    const timeSpan = (isFinite(firstT) && isFinite(lastT) && lastT > firstT) ? lastT - firstT : 0;
    const useTime = timeSpan > 0;
    const xAt = (i) => {
      if (snapshots.length === 1) return pad.l + plotW / 2;
      if (useTime && isFinite(times[i])) {
        const ratio = Math.max(0, Math.min(1, (times[i] - firstT) / timeSpan));
        return pad.l + plotW * ratio;
      }
      return pad.l + plotW * i / (snapshots.length - 1);
    };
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

    let xIdx;
    if (snapshots.length <= 1) {
      xIdx = [0];
    } else if (useTime) {
      const midTarget = firstT + timeSpan / 2;
      let midIdx = 0;
      let midDist = Infinity;
      times.forEach((t, i) => {
        if (!isFinite(t)) return;
        const d = Math.abs(t - midTarget);
        if (d < midDist) { midDist = d; midIdx = i; }
      });
      xIdx = Array.from(new Set([0, midIdx, snapshots.length - 1]));
    } else {
      xIdx = Array.from(new Set([0, Math.floor((snapshots.length - 1) / 2), snapshots.length - 1]));
    }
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
        if (!useTime) {
          selectWindow(Math.round(ratio * (snapshots.length - 1)));
          return;
        }
        const targetT = firstT + ratio * timeSpan;
        let bestIdx = 0;
        let bestDist = Infinity;
        times.forEach((t, i) => {
          if (!isFinite(t)) return;
          const d = Math.abs(t - targetT);
          if (d < bestDist) { bestDist = d; bestIdx = i; }
        });
        selectWindow(bestIdx);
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

  const DOMAIN_COLORS = ['#2563eb', '#0e9f9a', '#7c3aed', '#d97706', '#16a34a', '#dc2626', '#0891b2', '#64748b'];

  function renderDomainOverview(domains, ticks, oursAvg, attributedPerTick, residualPerTick, attrShare, residualShare) {
    let summary = '已归属领域 ' + fmtNanos(attributedPerTick) + ' / 拍';
    if (attrShare !== null) summary += '（占本模组 ' + fmtPercent(attrShare) + '）';
    summary += ' · 公共 / 未归属 ' + fmtNanos(residualPerTick) + ' / 拍';
    if (residualShare !== null) summary += '（' + fmtPercent(residualShare) + '）';
    summary += ' · 本模组每拍 ' + fmtNanos(oursAvg);
    if (!(oursAvg > 0)) {
      return '<div class="domain-summary">' + esc(summary) + '</div>'
        + '<div class="empty-note">本窗口缺少本模组总耗时读数，无法计算占比</div>';
    }
    const sorted = domains.slice().sort((a, b) => Number(b.totalNanos || 0) - Number(a.totalNanos || 0));
    const top = sorted.slice(0, 8);
    const restNanos = sorted.slice(8).reduce((sum, d) => sum + Number(d.totalNanos || 0), 0);
    const denom = Math.max(oursAvg, attributedPerTick + residualPerTick, 1);
    const segments = top.map((d, i) => {
      const perTick = Number(d.totalNanos || 0) / ticks;
      return {
        label: d.label || d.id,
        color: DOMAIN_COLORS[i % DOMAIN_COLORS.length],
        value: perTick,
        share: perTick / denom * 100
      };
    });
    if (sorted.length > 8) {
      const restPerTick = restNanos / ticks;
      segments.push({ label: '其他领域', color: '#94a3b8', value: restPerTick, share: restPerTick / denom * 100 });
    }
    if (residualPerTick > 0) {
      segments.push({ label: '公共 / 未归属', color: '#cbd5e1', value: residualPerTick, share: residualPerTick / denom * 100 });
    }
    const bar = segments.map((seg) => {
      const width = Math.max(0, Math.min(100, seg.share));
      const tip = seg.label + '：' + fmtNanos(seg.value) + ' / 拍，占本模组 ' + fmtPercent(seg.share);
      return '<div class="share-seg" style="width:' + width.toFixed(2) + '%;background:' + seg.color
        + '" title="' + esc(tip) + '"></div>';
    }).join('');
    const legend = segments.map((seg) =>
      '<span class="share-legend-item"><i style="background:' + seg.color + '"></i>'
      + esc(seg.label) + ' ' + esc(fmtPercent(seg.share)) + '</span>'
    ).join('');
    return '<div class="domain-summary">' + esc(summary) + '</div>'
      + '<div class="share-stack">' + bar + '</div>'
      + '<div class="share-legend">' + legend + '</div>';
  }

  function renderDomainTable(domains, ticks, oursAvg, attributedTotal) {
    let html = '<table class="data-table domain-table"><thead><tr>'
      + '<th>领域</th><th class="num">槽位次</th><th class="num">功能 / 容器级调用</th>'
      + '<th class="num">每拍均摊</th><th class="num">单次最大</th><th class="num">窗口合计</th>'
      + '<th class="num">占已归属</th><th class="num">占模组</th></tr></thead><tbody>';
    domains.forEach((d) => {
      const total = Number(d.totalNanos || 0);
      const perTick = total / ticks;
      const attrShare = attributedTotal > 0 ? total * 100 / attributedTotal : null;
      const oursShare = oursAvg > 0 ? perTick * 100 / oursAvg : null;
      html += '<tr data-domain-id="' + esc(d.id) + '"' + (d.id === selectedDomainId ? ' class="selected"' : '') + '>'
        + '<td><b>' + esc(d.label || d.id) + '</b><span class="domain-id">' + esc(d.id) + '</span></td>'
        + '<td class="num">' + fmtInt(d.slots) + '</td>'
        + '<td class="num">' + fmtInt(d.functionCalls) + ' / ' + fmtInt(d.containerDataCalls) + '</td>'
        + '<td class="num">' + fmtNanos(perTick) + '</td>'
        + '<td class="num">' + fmtNanos(d.maxNanos) + '</td>'
        + '<td class="num">' + fmtNanos(total) + '</td>'
        + '<td class="num">' + fmtPercent(attrShare) + '</td>'
        + '<td class="num">' + fmtPercent(oursShare) + '</td>'
        + '</tr>';
    });
    html += '</tbody></table>'
      + '<div class="domain-table-note">点击领域行查看成员功能；“槽位次”为窗口内每拍匹配槽位数累加（不是瞬时槽位数）；'
      + '“功能 / 容器级调用”为调用次数（功能 tick / 容器级数据 tick）；'
      + '“占模组”按每拍均摊除以本模组每拍平均耗时。</div>';
    return html;
  }

  function renderDomainDetail(s, domains, ticks) {
    const selectedEntry = domains.find((d) => d.id === selectedDomainId) || domains[0];
    if (!selectedEntry) return '';
    const funcMap = {};
    (s.functionTimings || []).forEach((r) => { funcMap[r.name] = r; });
    const dataMap = {};
    (s.containerDataTimings || []).forEach((r) => { dataMap[r.name] = r; });
    const slotMap = {};
    (s.livingItems || []).forEach((r) => { slotMap[r.name] = r.count; });
    const catalogEntry = domainCatalog.find((d) => d.id === selectedEntry.id);
    const names = new Set(catalogEntry && Array.isArray(catalogEntry.functions) ? catalogEntry.functions : []);
    Object.keys(funcMap).concat(Object.keys(dataMap), Object.keys(slotMap)).forEach((name) => {
      if ((functionDomainMap[name] || 'other') === selectedEntry.id) names.add(name);
    });
    const rows = Array.from(names).map((name) => {
      const f = funcMap[name];
      const d = dataMap[name];
      const fTotal = f ? Number(f.totalNanos || 0) : 0;
      const dTotal = d ? Number(d.totalNanos || 0) : 0;
      return {
        name: name,
        slots: slotMap[name] || 0,
        f: f,
        d: d,
        total: fTotal + dTotal,
        max: Math.max(f ? Number(f.maxNanos || 0) : 0, d ? Number(d.maxNanos || 0) : 0)
      };
    }).sort((a, b) => b.total - a.total || a.name.localeCompare(b.name));

    let html = '<div class="domain-detail-head">成员功能 · <b>' + esc(selectedEntry.label || selectedEntry.id) + '</b>'
      + '<span class="domain-id">' + esc(selectedEntry.id) + '</span>'
      + '<span class="domain-detail-summary">合计 ' + esc(fmtNanos(selectedEntry.totalNanos))
      + ' · ' + esc(fmtNanos(Number(selectedEntry.totalNanos || 0) / ticks)) + ' / 拍</span></div>';
    if (!rows.length) {
      return html + '<div class="empty-note">该领域本窗口没有成员功能记录</div>';
    }
    html += '<table class="data-table domain-detail-table"><thead><tr>'
      + '<th>功能 ID</th><th class="num">槽位次</th><th class="num">功能 tick 调用</th><th class="num">功能 tick 合计</th>'
      + '<th class="num">容器级调用</th><th class="num">容器级合计</th><th class="num">单次最大</th></tr></thead><tbody>';
    rows.forEach((r) => {
      html += '<tr><td>' + esc(r.name) + '</td>'
        + '<td class="num">' + (r.slots > 0 ? fmtInt(r.slots) : '—') + '</td>'
        + '<td class="num">' + (r.f ? fmtInt(r.f.calls) : '—') + '</td>'
        + '<td class="num">' + (r.f ? fmtNanos(r.f.totalNanos) : '—') + '</td>'
        + '<td class="num">' + (r.d ? fmtInt(r.d.calls) : '—') + '</td>'
        + '<td class="num">' + (r.d ? fmtNanos(r.d.totalNanos) : '—') + '</td>'
        + '<td class="num">' + (r.max > 0 ? fmtNanos(r.max) : '—') + '</td></tr>';
    });
    return html + '</tbody></table>';
  }

  function renderDomainSection(s) {
    const overviewEl = $('domainOverview');
    const tableEl = $('domainTable');
    const detailEl = $('domainDetail');
    if (!overviewEl || !tableEl || !detailEl) return;
    const domains = Array.isArray(s.domainTimings) ? s.domainTimings : [];
    if (!domains.length) {
      overviewEl.innerHTML = '';
      tableEl.innerHTML = '<div class="empty-note">本窗口没有领域统计（旧版报告不包含该字段）</div>';
      detailEl.innerHTML = '';
      return;
    }
    if (!selectedDomainId || !domains.some((d) => d.id === selectedDomainId)) {
      selectedDomainId = domains[0].id;
    }
    const ticks = Math.max(1, Number(s.ticks) || 0);
    const oursAvg = Number(s.oursAvgNanos || 0);
    const attributedTotal = domains.reduce((sum, d) => sum + Number(d.totalNanos || 0), 0);
    const attributedPerTick = attributedTotal / ticks;
    const residualPerTick = oursAvg > 0 ? Math.max(0, oursAvg - attributedPerTick) : 0;
    const attrShare = oursAvg > 0 ? Math.min(100, attributedPerTick * 100 / oursAvg) : null;
    const residualShare = oursAvg > 0 ? Math.max(0, 100 - Math.min(100, attributedPerTick * 100 / oursAvg)) : null;

    overviewEl.innerHTML = renderDomainOverview(domains, ticks, oursAvg, attributedPerTick, residualPerTick, attrShare, residualShare);
    tableEl.innerHTML = renderDomainTable(domains, ticks, oursAvg, attributedTotal);
    tableEl.querySelectorAll('tr[data-domain-id]').forEach((row) => {
      row.addEventListener('click', () => {
        const id = row.getAttribute('data-domain-id');
        if (!id || id === selectedDomainId) return;
        selectedDomainId = id;
        renderDomainSection(s);
      });
    });
    detailEl.innerHTML = renderDomainDetail(s, domains, ticks);
  }

  const BLOCK_SCAN_CHILDREN = ['dispatch', 'idle_probe', 'scan', 'func_tick', 'container_data', 'stress', 'flush_slots'];
  const BLOCK_SCAN_TOP = ['maintain', 'traverse', 'chunk_loop', 'capability', 'container_total'];
  const BLOCK_SCAN_LABELS = {
    maintain: '缓存维护 / 重扫',
    traverse: '区块集合 / 定位 / 移除',
    chunk_loop: '区块内 BE 遍历 / 过滤',
    capability: '能力查询（getCapability）',
    container_total: '方块容器处理合计',
    dispatch: '上下文构建 / 去重',
    idle_probe: '静息探测 / 早退',
    scan: '前置 + 分组扫描',
    func_tick: '功能 tick',
    container_data: '容器级数据 tick',
    stress: '写回钩子',
    flush_slots: '脏槽刷新'
  };

  function renderBlockScanBreakdown(s) {
    const el = $('blockScanPhases');
    const note = $('blockScanNote');
    if (!el) return;
    if (!Array.isArray(s.blockScanPhases)) {
      el.innerHTML = '<div class="empty-note">旧版报告不包含 blockScan 拆解数据，请用新版本重新导出</div>';
      if (note) note.textContent = '';
      return;
    }
    if (!s.blockScanPhases.length) {
      el.innerHTML = '<div class="empty-note">本窗口没有 blockScan 拆解记录（可能未启用方块容器扫描）</div>';
      if (note) note.textContent = '';
      return;
    }
    const ticks = Math.max(1, Number(s.ticks) || 0);
    const byName = {};
    s.blockScanPhases.forEach((p) => { byName[p.name] = p; });
    const tickPhase = (s.tickPhases || []).find((p) => p.name === 'blockScan');
    const tickPhaseAvg = tickPhase ? Number(tickPhase.avgNanos || 0) : 0;
    const topSum = BLOCK_SCAN_TOP.reduce((sum, name) => {
      const p = byName[name];
      return sum + (p ? Number(p.totalNanos || 0) : 0);
    }, 0);
    const totalNanos = Math.max(tickPhaseAvg > 0 ? tickPhaseAvg * ticks : 0, topSum);
    const blockAvg = totalNanos / ticks;
    const container = byName.container_total;
    const childSum = BLOCK_SCAN_CHILDREN.reduce((sum, name) => {
      const p = byName[name];
      return sum + (p ? Number(p.totalNanos || 0) : 0);
    }, 0);
    const containerOther = container ? Math.max(0, Number(container.totalNanos || 0) - childSum) : 0;
    const topResidual = Math.max(0, totalNanos - topSum);
    const rows = [];
    function addRaw(name) {
      const p = byName[name];
      if (!p) return;
      rows.push({
        label: BLOCK_SCAN_LABELS[name] || name,
        key: name,
        child: BLOCK_SCAN_CHILDREN.indexOf(name) >= 0,
        totalNanos: Number(p.totalNanos || 0),
        calls: Number(p.calls || 0),
        maxNanos: Number(p.maxNanos || 0)
      });
    }
    ['maintain', 'traverse', 'chunk_loop', 'capability', 'container_total'].forEach(addRaw);
    if (container) {
      BLOCK_SCAN_CHILDREN.forEach(addRaw);
      if (containerOther > 0) {
        rows.push({ label: '容器其余（未归类）', child: true, totalNanos: containerOther, calls: null, maxNanos: null });
      }
    }
    if (topResidual > 0) {
      rows.push({ label: '外层其余（未归类）', child: false, totalNanos: topResidual, calls: null, maxNanos: null });
    }
    const maxPerTick = Math.max(1, blockAvg);
    el.innerHTML = rows.map((r) => {
      const perTick = r.totalNanos / ticks;
      const share = totalNanos > 0 ? r.totalNanos * 100 / totalNanos : 0;
      const width = Math.min(100, Math.max(perTick > 0 ? 1.5 : 0, perTick / maxPerTick * 100));
      const subParts = ['窗口合计 ' + fmtNanos(r.totalNanos)];
      if (r.calls !== null) subParts.push('调用 ' + fmtInt(r.calls) + ' 次');
      if (r.maxNanos !== null) subParts.push('单次最大 ' + fmtNanos(r.maxNanos));
      const tip = (r.key ? r.key + '：' : '') + r.label + '，每拍 ' + fmtNanos(perTick)
        + '，占 blockScan ' + fmtPercent(share) + '，窗口合计 ' + fmtNanos(r.totalNanos);
      return '<div class="bar-row" title="' + esc(tip) + '">'
        + '<div class="bar-label' + (r.child ? ' child' : '') + '">' + esc(r.label) + '</div>'
        + '<div class="bar-track"><div class="bar-fill" style="width:' + width.toFixed(1)
        + '%;background:' + (r.child ? 'var(--teal)' : 'var(--accent)') + '"></div></div>'
        + '<div class="bar-value">' + esc(fmtNanos(perTick)) + ' / 拍 · ' + esc(fmtPercent(share))
        + '<small>' + esc(subParts.join(' · ')) + '</small></div>'
        + '</div>';
    }).join('');
    if (note) {
      note.textContent = '本窗口 blockScan 平均 ' + fmtNanos(blockAvg) + ' / 拍；条目宽度与百分比按 blockScan 每拍均摊计算；'
        + '缩进项是 processContainerAt 内部的拆分（其余 = 父项减去已列子项）。';
    }
  }

  function renderDetails() {
    const s = snapshots[selected];
    if (!s) return;

    const kind = s.partial ? '进行中窗口（未结算）' : '已结算窗口';
    $('windowLabel').textContent = kind + ' · 结束于 ' + timeFull(s.capturedAtMs)
      + ' · 覆盖 ' + (Number(s.windowMs) / 1000).toFixed(1) + ' 秒 · ' + fmtInt(s.ticks) + ' ticks';

    renderDomainSection(s);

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

    renderBlockScanBreakdown(s);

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

    const slotTicks = Math.max(1, Number(s.ticks) || 0);
    if (s.livingItems && s.livingItems.length) {
      $('livingItems').innerHTML = s.livingItems.map((it) => {
        const count = Number(it.count || 0);
        const avg = count / slotTicks;
        const avgText = avg.toFixed(1).replace(/\.0$/, '');
        return '<span class="chip" title="槽位次 = 窗口内每拍匹配槽位数累加，不是瞬时槽位数"><b>'
          + esc(it.name) + '</b>均 ' + avgText + ' 槽/拍'
          + '<span class="chip-sub">' + fmtInt(it.count) + ' 槽位次</span></span>';
      }).join('');
    } else {
      $('livingItems').innerHTML = '<div class="empty-note">本窗口没有活物品槽位次记录</div>';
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