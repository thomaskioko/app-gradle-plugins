(() => {
  "use strict";
  const root = document.querySelector("#health");
  const get = id => root.querySelector("#" + id);
  const views = root.querySelectorAll("[data-view]");
  const periods = root.querySelectorAll("[data-days]");
  const builds = {
    apk: ["Android APK", "Clean Android debug APK", "Linux"],
    "ios-shared": ["iOS shared", "Clean simulator framework · Shared generation", "macOS"],
    "ios-simulator": ["iOS simulator", "Clean simulator framework · Simulator-only generation", "macOS"],
    "ios-body": ["Kotlin body edit", "Simulator rebuild after a Kotlin body edit", "macOS"],
  };
  const metrics = {
    builds: {total_ms: "Elapsed time", configure_build_ms: "Configuration",
      configuration_ms: "Project evaluation", script_compilation_ms: "Script compilation", executed: "Tasks"},
    ci: {total_ms: "Execution time", queue_ms: "Queue time"},
  };
  const pageSize = 10;
  const repo = "https://github.com/thomaskioko/app-gradle-plugins";
  let data, view = "builds", days = 30, key, page = 0;
  let rows = [], samples = false;

  function median(numbers) {
    const values = numbers.filter(n => n != null).sort((a, b) => a - b);
    if (!values.length) return null;
    const middle = Math.floor(values.length / 2);
    return (values[middle] + values[values.length - 1 - middle]) / 2;
  }

  function format(n, field) {
    if (n == null) return "—";
    if (field === "executed") return String(n);
    if (n < 1000) return Number(n.toFixed(1)) + " ms";
    if (n < 60000) return Number((n / 1000).toFixed(2)) + " s";
    const seconds = Math.round(n / 1000);
    return Math.floor(seconds / 60) + "m " + seconds % 60 + "s";
  }

  function stamp(date) {
    return date.slice(5, 10) + " " + date.slice(11, 16);
  }

  function runLink(row) {
    return repo + "/actions/runs/" + row.id + (row.attempt ? "/attempts/" + row.attempt : "");
  }

  function element(tag, value) {
    const el = document.createElement(tag);
    el.textContent = value;
    return el;
  }

  function render() {
    const ci = view === "ci";
    const since = Date.parse(data.asOf) - (days - 1) * 86400000;
    const within = row => Date.parse(row.date) >= since;
    const runs = data.runs.filter(within);
    const series = ci
      ? Object.fromEntries(Object.entries(data.jobs).map(([k, v]) => [k, v.filter(within)]))
      : Object.fromEntries(Object.keys(builds).map(k => [k, runs]));
    const keys = Object.keys(series).filter(k => series[k].length);
    views.forEach(b => b.setAttribute("aria-pressed", b.dataset.view === view));
    periods.forEach(b => b.setAttribute("aria-pressed", Number(b.dataset.days) === days));
    get("results").hidden = !keys.length;
    get("empty").hidden = keys.length > 0;
    if (!keys.length) {
      get("empty").textContent = "No successful " + (ci ? "jobs" : "benchmarks") +
        " available for the last " + days + " days.";
      return;
    }
    if (!keys.includes(key)) key = keys[0];
    const cards = get("cards");
    cards.replaceChildren();
    for (const name of keys) {
      const items = series[name];
      const last = items.at(-1);
      const duration = median((ci ? items : last.samples[name]).map(r => r.total_ms));
      const button = element("button", "");
      button.setAttribute("aria-pressed", name === key);
      button.append(element("span", ci ? name : builds[name][0]), element("strong", format(duration)),
        element("small", ci ? "Median · " + items.length + " attempts" : builds[name][2] + " · Latest median"));
      button.onclick = () => {
        key = name;
        cards.querySelectorAll("button").forEach(b => b.setAttribute("aria-pressed", b === button));
        selectSeries(series[name]);
      };
      cards.append(button);
    }
    const metric = get("metric");
    const previousMetric = metric.value;
    metric.replaceChildren(...Object.entries(metrics[view]).map(([id, label]) => new Option(label, id)));
    if (Object.hasOwn(metrics[view], previousMetric)) metric.value = previousMetric;
    const scope = get("scope");
    const previousRun = scope.value;
    scope.hidden = ci || runs.length < 2;
    scope.replaceChildren(new Option("Run history", ""), ...runs.toReversed().map(r =>
      new Option(stamp(r.date) + " UTC", String(r.id))));
    if (!ci && runs.some(r => String(r.id) === previousRun)) scope.value = previousRun;
    scope.onchange = () => selectSeries(series[key]);
    selectSeries(series[key]);
  }

  function selectSeries(items) {
    const ci = view === "ci";
    const choice = get("scope").value;
    const selected = items.find(r => String(r.id) === choice) || items.at(-1);
    samples = !ci && (items.length === 1 || !!choice);
    page = 0;
    if (ci) {
      rows = items;
    } else if (samples) {
      rows = selected.samples[key];
    } else {
      rows = items.map(r => {
        const row = {...r};
        for (const field of Object.keys(metrics.builds)) row[field] = median(r.samples[key].map(s => s[field]));
        return row;
      });
    }
    get("series").textContent = ci ? key : builds[key][1];
    get("context").textContent = ci ? "Successful jobs on main · " + items.length + " attempts"
      : samples ? "Gradle Profiler · " + selected.date.slice(0, 10) + " · " + selected.commit.slice(0, 7)
      : "Gradle Profiler · " + items.length + " runs";
    get("latest").href = runLink(selected);
    get("latest").textContent = samples ? "View run ↗" : "Latest run ↗";
    get("caption").textContent = samples ? "Measured builds in order · Warmups excluded"
      : "Oldest to newest · UTC";
    get("records").textContent = ci ? "Job attempts" : samples ? "Measured builds" : "Run medians";
    get("explanation").textContent = ci
      ? "Each successful job on a push to main counts once per attempt. Queue time ends when the job starts. A dash means GitHub did not report a time."
      : "Standalone projects run with the build and configuration caches off. Configuration includes project evaluation. " +
        (items.length === 1 ? "History appears after a second run." : "Select a run to see its individual builds.");
    draw();
    table();
  }

  function table() {
    const slice = samples ? rows : rows.toReversed().slice(page * pageSize, (page + 1) * pageSize);
    const fields = metrics[view];
    const header = element("tr", "");
    const titles = samples ? ["Build"] : ["Date (UTC)", "Run"];
    for (const title of [...titles, ...Object.values(fields)]) header.append(element("th", title));
    root.querySelector("thead").replaceChildren(header);
    root.querySelector("tbody").replaceChildren(...slice.map((row, i) => {
      const tr = element("tr", "");
      if (samples) tr.append(element("td", i + 1));
      else {
        const anchor = element("a", row.commit.slice(0, 7));
        anchor.href = runLink(row);
        const cell = element("td", "");
        cell.append(anchor);
        tr.append(element("td", stamp(row.date)), cell);
      }
      for (const field of Object.keys(fields)) tr.append(element("td", format(row[field], field)));
      return tr;
    }));
    const pages = Math.ceil(rows.length / pageSize);
    root.querySelector(".health-pager").hidden = samples || pages <= 1;
    get("previous").disabled = page === 0;
    get("next").disabled = page + 1 >= pages;
    get("page").textContent = (page + 1) + " / " + pages;
  }

  function draw() {
    const plot = get("plot");
    const field = get("metric").value;
    const values = rows.map(row => row[field]);
    const middle = median(values);
    get("value").textContent = format(middle, field);
    get("description").textContent = "Median " + metrics[view][field].toLowerCase() +
      " · " + (samples ? rows.length + " builds" : days + " days");
    plot.replaceChildren();
    if (middle == null) {
      plot.textContent = "No measurements available.";
      return;
    }
    const width = plot.clientWidth;
    if (!width) return;
    const height = width < 460 ? 185 : 225;
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", "0 0 " + width + " " + height);
    svg.setAttribute("aria-hidden", "true");
    function shape(name, attrs, label) {
      const node = document.createElementNS(svg.namespaceURI, name);
      for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, v);
      if (label != null) node.textContent = label;
      svg.append(node);
      return node;
    }

    const left = 62, bottom = height - 29, right = width - 7;
    const step = (right - left) / rows.length;
    const x = i => left + (i + .5) * step;
    const max = Math.max(...values);
    const scale = field !== "executed" && max >= 120000 ? 60000 : 1;
    const unit = scale * 10 ** Math.floor(Math.log10(max / 4 / scale || 1));
    const tick = Math.max(1, Math.ceil(max / (4 * unit)) * unit);
    const y = n => bottom - (bottom - 14) * n / (tick * 4);
    for (let i = 0; i <= 4; i++) {
      const pos = y(tick * i);
      shape("line", {x1: left, x2: right, y1: pos, y2: pos, class: "grid"});
      shape("text", {x: left - 9, y: pos + 4, "text-anchor": "end"}, i ? format(tick * i, field) : "0");
    }
    const hint = element("span", "");
    hint.className = "hint";
    hint.hidden = true;
    const bars = samples || rows.length < 3;
    if (!bars) {
      let path = "", connected = false;
      values.forEach((v, i) => {
        if (v != null) path += (connected ? "L" : "M") + x(i) + "," + y(v);
        connected = v != null;
      });
      shape("path", {d: path, class: "trend"});
    }
    const barWidth = Math.min(64, step * .55);
    const every = Math.max(1, Math.ceil(72 / step));
    let previousDate;
    values.forEach((v, i) => {
      const date = samples ? "#" + (i + 1) : rows[i].date.slice(5, 10);
      if ((samples || (i + Math.floor(every / 2)) % every === 0) && date !== previousDate) {
        previousDate = date;
        shape("text", {x: x(i), y: bottom + 20, "text-anchor": "middle"}, date);
      }
      if (v != null) {
        if (bars) {
          shape("rect", {x: x(i) - barWidth / 2, y: y(v), width: barWidth,
            height: Math.max(1, bottom - y(v)), rx: 3, class: "mark"});
          if (step > 74) shape("text", {x: x(i), y: y(v) - 6, "text-anchor": "middle"}, format(v, field));
        } else {
          shape("circle", {cx: x(i), cy: y(v), r: 3, class: "mark"});
        }
      }
      const target = shape("rect", {x: x(i) - step / 2, y: 0, width: step, height: bottom, fill: "transparent", class: "hit"});
      target.onpointerenter = () => {
        hint.textContent = (samples ? date : stamp(rows[i].date)) + " · " + format(v, field);
        hint.hidden = false;
        hint.style.left = Math.max(0, Math.min(x(i) - hint.offsetWidth / 2, width - hint.offsetWidth)) + "px";
      };
    });
    svg.onpointerleave = () => { hint.hidden = true; };
    plot.append(svg, hint);
  }

  views.forEach(b => b.onclick = () => { view = b.dataset.view; render(); });
  periods.forEach(b => b.onclick = () => { days = Number(b.dataset.days); render(); });
  get("metric").onchange = draw;
  get("previous").onclick = () => { page--; table(); };
  get("next").onclick = () => { page++; table(); };
  fetch("data.json").then(response => {
    if (!response.ok) throw new Error("Missing build health snapshot");
    return response.json();
  }).then(snapshot => {
    data = snapshot;
    get("updated").textContent = "Updated " + data.asOf + " UTC";
    get("dashboard").hidden = false;
    render();
    get("health-message").hidden = true;
    let lastWidth;
    new ResizeObserver(([entry]) => {
      if (entry.contentRect.width !== lastWidth && entry.contentRect.width) {
        lastWidth = entry.contentRect.width;
        draw();
      }
    }).observe(get("plot"));
  }).catch(() => {
    get("dashboard").hidden = true;
    get("health-message").prepend("Build health data is unavailable. ");
  });
})();
