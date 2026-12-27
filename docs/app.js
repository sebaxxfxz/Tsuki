const songs = {
  verano: {title: "Fin de Verano", artist: "Los Satélites", len: 222, lines: ["Guardo arena en los bolsillos", "y una tarde sin final", "si me buscas en septiembre", "sigo oyendo el mismo mar"]},
  jardin: {title: "Jardín de Papel", artist: "Norte Claro", len: 176, lines: ["Planté una carta en el patio", "y creció sin preguntar", "ahora hay hojas con tu nombre", "que no dejan de brotar"]},
  lluvia: {title: "Lluvia en Cristal", artist: "Marta Ejemplo", len: 208, lines: ["Cae despacio en la ventana", "lo que no supe decir", "cada gota lleva un círculo", "que se abre hasta dormir"]},
  marea: {title: "Marea de Neón", artist: "Luna Ficticia", len: 214, lines: ["Sube la noche, baja el temor", "todo se mueve con otro color", "quédate cerca, no digas adiós", "que el mar nos lleva la voz"]}
};
const ids = Object.keys(songs), START = 78;
const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
const root = document.documentElement, cookie = $(".cookie"), seek = $("#seek"), pos = $("#pos"), phone = $(".phone"), mini = $("#mini");
const calm = matchMedia("(prefers-reduced-motion: reduce)");
const LOOP = 10, BEAT = LOOP / 16;
let view = "swipe", playing = false, speed = 1, heroOn = true, lyricsOn = true, shown = -1, mixing = 0, t = 0, last = 0, words = [], total = 0, current = null;

const clock = s => Math.floor(s / 60) + ":" + String(Math.floor(s % 60)).padStart(2, "0");
const neighbour = step => ids[(ids.indexOf(root.dataset.song) + step + ids.length) % ids.length];

function draw() {
  const song = songs[root.dataset.song], now = START + t;
  if (heroOn) {
    if (!calm.matches) cookie.style.scale = 1 + .05 * Math.exp(-5 * (t / BEAT % 1));
    const quarter = Math.floor(now * 4);
    if (quarter !== shown) {
      shown = quarter;
      seek.style.width = now / song.len * 100 + "%";
      pos.textContent = clock(now);
    }
  }
  if (!lyricsOn && !(heroOn && view === "mini")) return;
  let line = words[0].line;
  for (const w of words) {
    const p = Math.min(1, Math.max(0, (t - w.at) / w.dur));
    if (p !== w.p) w.el.style.setProperty("--p", (w.p = p) * 100 + "%");
    if (t >= w.at) line = w.line;
  }
  if (line !== current) {
    current?.classList.remove("now");
    (current = line).classList.add("now");
    const at = [...line.parentNode.children].indexOf(line);
    [...mini.children].forEach((li, i) => li.classList.toggle("now", i === at));
  }
}

function mix() {
  const v = $("#mix").value / 100;
  $("#mix").style.setProperty("--v", v);
  for (const [deck, gain] of [["a", Math.cos(v * Math.PI / 2)], ["b", Math.sin(v * Math.PI / 2)]]) {
    $(`#${deck}-vol`).textContent = Math.round(gain * 100) + " %";
    $(`#${deck}-art`).style.transform = `scale(${.45 + .55 * gain}) rotate(${v * 120}deg)`;
  }
  setGains(v);
}

function paintBar() {
  $("meta[name=theme-color]").content = getComputedStyle(document.body).backgroundColor;
}

function load(id) {
  root.dataset.song = id;
  const song = songs[id], next = neighbour(1);
  $("#cover").setAttribute("href", "#c-" + id);
  $("#song").textContent = song.title;
  $("#artist").textContent = song.artist;
  $("#len").textContent = clock(song.len);
  $(`input[value=${id}]`).checked = true;
  $("#a-use").setAttribute("href", "#c-" + id);
  $("#b-use").setAttribute("href", "#c-" + next);
  $("#a-name").textContent = song.title;
  $("#b-name").textContent = songs[next].title;
  words = []; total = .4; t = 0; shown = -1; current = null;
  $("#lines").replaceChildren(...song.lines.map(text => {
    const li = document.createElement("li");
    text.split(" ").forEach((word, i) => {
      const el = document.createElement("span"), dur = .22 + word.length * .065;
      el.textContent = word;
      if (i) li.append(" ");
      li.append(el);
      words.push({el, line: li, at: total, dur, p: -1});
      total += dur;
    });
    total += .5;
    return li;
  }));
  total += 1;
  mini.replaceChildren(...song.lines.map(text => Object.assign(document.createElement("li"), {textContent: text})));
  $("#queue").replaceChildren(...[1, 2, 3].map(step => {
    const li = document.createElement("li"), other = neighbour(step);
    li.innerHTML = `<button type="button" class="state"><svg viewBox="0 0 100 100" aria-hidden="true"><use href="#c-${other}"/></svg><span><b>${songs[other].title}</b><small>${songs[other].artist}</small></span></button>`;
    li.firstChild.onclick = e => go(step, e.currentTarget);
    return li;
  }));
  draw();
  $("#mix").value = 0;
  mix();
  playTunes();
}

function reveal(change, from) {
  if (!document.startViewTransition || calm.matches || document.hidden) return change();
  const box = (from || phone).getBoundingClientRect(), x = box.x + box.width / 2, y = box.y + box.height / 2;
  const radius = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
  document.startViewTransition(change).ready.then(() => root.animate(
    {clipPath: [`circle(0 at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`]},
    {duration: 650, easing: "cubic-bezier(.2,0,0,1)", pseudoElement: "::view-transition-new(root)"}
  )).catch(() => {});
}

const tunes = {
  verano: {wave: "triangle", chords: [[48, 60, 64, 67], [43, 59, 62, 67], [45, 60, 64, 69], [41, 60, 65, 69]], steps: [0, 1, 2, 3, 2, 1, 2, 3]},
  jardin: {wave: "sine", chords: [[41, 60, 65, 69], [48, 60, 64, 67], [43, 59, 62, 67], [45, 60, 64, 69]], steps: [1, 3, 2, 3, 1, 3, 2, 3]},
  lluvia: {wave: "sine", chords: [[45, 72, 76, 81], [41, 72, 77, 81], [48, 72, 76, 79], [43, 71, 74, 79]], steps: [3, 2, 1, 2, 3, 1, 2, 1]},
  marea: {wave: "sawtooth", chords: [[45, 57, 60, 64], [41, 57, 60, 65], [48, 55, 60, 64], [43, 55, 59, 62]], steps: [1, 1, 2, 1, 3, 1, 2, 3]}
};
const cache = {};
let audio = null, out = null, decks = [], startedAt = 0, request = 0;

function tune(id) {
  return cache[id] ??= (async () => {
    const rate = 44100, tail = 2, off = new OfflineAudioContext(1, (LOOP + tail) * rate, rate), {wave, chords, steps} = tunes[id];
    const note = (midi, at, length, type, gain, cut) => {
      const osc = off.createOscillator(), env = off.createGain(), low = off.createBiquadFilter();
      osc.type = type;
      osc.frequency.value = 440 * 2 ** ((midi - 69) / 12);
      low.frequency.value = cut;
      env.gain.setValueAtTime(0, at);
      env.gain.linearRampToValueAtTime(gain, at + .012);
      env.gain.exponentialRampToValueAtTime(.0001, at + length);
      osc.connect(low).connect(env).connect(off.destination);
      osc.start(at);
      osc.stop(at + length);
      return osc;
    };
    chords.forEach((chord, bar) => {
      const start = bar * 4 * BEAT;
      note(chord[0], start, 4 * BEAT, "sine", .3, 400);
      chord.slice(1).forEach(n => note(n, start, 4 * BEAT, "triangle", .05, 900));
      steps.forEach((step, i) => note(chord[step] + 12, start + i * BEAT / 2, .9, wave, .13, 1800));
      for (let beat = 0; beat < 4; beat += 2) {
        const at = start + beat * BEAT;
        note(48, at, .22, "sine", .4, 500).frequency.exponentialRampToValueAtTime(42, at + .15);
      }
    });
    const raw = (await off.startRendering()).getChannelData(0), loop = new AudioBuffer({length: LOOP * rate, sampleRate: rate}), data = loop.getChannelData(0);
    data.set(raw.subarray(0, data.length));
    for (let i = 0; i < tail * rate; i++) data[i] += raw[data.length + i];
    return loop;
  })();
}

function setGains(v) {
  if (!audio || decks.length < 2) return;
  decks[0].gain.gain.setTargetAtTime(Math.cos(v * Math.PI / 2), audio.currentTime, .03);
  decks[1].gain.gain.setTargetAtTime(Math.sin(v * Math.PI / 2), audio.currentTime, .03);
}

const soundOn = () => $("#sound").getAttribute("aria-pressed") === "true";

async function playTunes() {
  if (!audio) return;
  const mine = ++request;
  const buffers = await Promise.all([tune(root.dataset.song), tune(neighbour(1))]);
  if (mine !== request) return;
  const now = audio.currentTime, phase = decks.length ? (now - startedAt) * speed % LOOP : 0;
  for (const {source, gain} of decks) {
    gain.gain.setTargetAtTime(0, now, .04);
    source.stop(now + .3);
  }
  decks = buffers.map(buffer => {
    const source = new AudioBufferSourceNode(audio, {buffer, loop: true, playbackRate: speed}), gain = new GainNode(audio, {gain: 0});
    source.connect(gain).connect(out);
    source.start(now, phase);
    return {source, gain};
  });
  startedAt = now - phase / speed;
  setGains($("#mix").value / 100);
}

function setSpeed(value) {
  if (audio && decks.length) {
    startedAt = audio.currentTime - (audio.currentTime - startedAt) * speed / value;
    for (const {source} of decks) source.playbackRate.value = value;
  }
  speed = value;
}

function syncAudio() {
  if (audio) playing && soundOn() && !document.hidden ? audio.resume() : audio.suspend();
}

function setSound(on) {
  $("#sound").setAttribute("aria-pressed", on);
  $("#sound span").textContent = on ? "Con sonido" : "Activar sonido";
  if (on && !audio) {
    audio = new AudioContext();
    out = new GainNode(audio, {gain: .5});
    out.connect(audio.destination);
    playTunes();
  }
  if (on && !playing) setPlaying(true);
  syncAudio();
}

function autoMix() {
  cancelAnimationFrame(mixing);
  const slider = $("#mix"), from = +slider.value, start = performance.now();
  const step = now => {
    const p = Math.min(1, (now - start) / 4000);
    slider.value = from + (100 - from) * p;
    mix();
    if (p < 1) mixing = requestAnimationFrame(step);
    else { mixing = 0; reveal(() => load(neighbour(1)), $("#b-art")); }
  };
  if (!playing) setPlaying(true);
  mixing = requestAnimationFrame(step);
}

function stopMix() {
  cancelAnimationFrame(mixing);
  mixing = 0;
}

function go(step, from) {
  stopMix();
  reveal(() => load(neighbour(step)), from);
}

let snackTimer;
function snack(text) {
  $("#snack").textContent = text;
  $("#snack").classList.add("show");
  clearTimeout(snackTimer);
  snackTimer = setTimeout(() => $("#snack").classList.remove("show"), 5000);
}

function frame(ms) {
  if (!playing) return;
  t = (t + Math.min(.1, (ms - last) / 1000) * speed) % total;
  last = ms;
  draw();
  requestAnimationFrame(frame);
}

function setPlaying(on) {
  const was = playing;
  playing = on;
  document.body.classList.toggle("playing", on);
  const label = on ? "Pausar" : "Reproducir";
  $$("[data-toggle]").forEach(b => b.setAttribute("aria-label", label));
  $("[data-label]").textContent = label;
  if (on && !was) { last = performance.now(); requestAnimationFrame(frame); }
  if (!on) stopMix();
  syncAudio();
}

function setTheme(theme) {
  root.dataset.theme = theme;
  $(`[name=theme][value=${theme}]`).checked = true;
  try { localStorage.setItem("theme", theme); } catch {}
  paintBar();
}

$$("[data-toggle]").forEach(b => b.onclick = () => setPlaying(!playing));
$$("[name=song]").forEach(r => r.onchange = () => { stopMix(); reveal(() => load(r.value), r); });
$$("[name=speed]").forEach(r => r.onchange = () => setSpeed(+r.value));
$$("[name=theme]").forEach(r => r.onchange = () => reveal(() => setTheme(r.value), r));
$$("[data-step]").forEach(b => b.onclick = () => go(+b.dataset.step, b));
$$("[name=view]").forEach(r => r.onchange = () => {
  view = r.value;
  for (const id of ["swipe", "queue", "mini"]) $("#" + id).toggleAttribute("hidden", id !== view);
  current?.classList.remove("now");
  current = null;
  draw();
});
$("#hour").textContent = new Date().toLocaleTimeString("es", {hour: "2-digit", minute: "2-digit", hour12: false});
$("#mix").oninput = () => { stopMix(); mix(); };
$("#automix").onclick = autoMix;
$("#sound").onclick = () => setSound(!soundOn());
document.onvisibilitychange = syncAudio;
$("#fav").onclick = e => e.currentTarget.setAttribute("aria-pressed", e.currentTarget.getAttribute("aria-pressed") !== "true");
$("#mode").onclick = e => reveal(() => setTheme(getComputedStyle(root).colorScheme === "dark" || root.dataset.theme === "auto" && matchMedia("(prefers-color-scheme: dark)").matches ? "light" : "dark"), e.currentTarget);

const swipe = $("#swipe");
let grab = null;
swipe.onpointerdown = e => { grab = e.clientX; swipe.setPointerCapture(e.pointerId); };
swipe.onpointermove = e => { if (grab !== null) swipe.style.transform = `translateX(${e.clientX - grab}px) rotate(${(e.clientX - grab) / 24}deg)`; };
swipe.onpointerup = swipe.onpointercancel = e => {
  if (grab === null) return;
  const moved = e.type === "pointerup" ? e.clientX - grab : 0, from = swipe.style.transform;
  grab = null;
  swipe.style.transform = "";
  if (Math.abs(moved) > 60) go(moved < 0 ? 1 : -1);
  else if (from && !calm.matches) swipe.animate({transform: [from, "none"]}, {duration: 500, easing: "cubic-bezier(.38,1.21,.22,1)"});
};

if (matchMedia("(hover: hover)").matches && !calm.matches) {
  const stage = $(".play-panel");
  stage.onpointermove = e => {
    const box = stage.getBoundingClientRect();
    phone.style.setProperty("--ry", ((e.clientX - box.x) / box.width - .5) * 14 + "deg");
    phone.style.setProperty("--shine", ((e.clientX - box.x) / box.width - .5) * 50);
    phone.style.setProperty("--rx", (.5 - (e.clientY - box.y) / box.height) * 10 + "deg");
  };
  stage.onpointerleave = () => { phone.style.removeProperty("--shine"); phone.style.removeProperty("--rx"); phone.style.removeProperty("--ry"); };
}

const seen = {hero: true, get: false};
const watcher = new IntersectionObserver(entries => {
  for (const {target, isIntersecting} of entries) {
    if (target.matches(".hero")) { heroOn = seen.hero = isIntersecting; target.classList.toggle("idle", !isIntersecting); }
    else if (target.id === "letras") lyricsOn = isIntersecting;
    else seen.get = isIntersecting;
  }
  $("#fab").classList.toggle("show", !seen.hero && !seen.get);
});
[$(".hero"), $("#letras"), $("#descargar")].forEach(el => watcher.observe(el));
$$("[data-slide]").forEach(b => b.onclick = () => {
  const list = $("#shots");
  list.scrollBy({left: b.dataset.slide * (list.firstElementChild.offsetWidth + 8), behavior: calm.matches ? "auto" : "smooth"});
});

$("#wave").setAttribute("d", "M-32 10" + "q8 -14 16 0t16 0".repeat(24));
$(`[name=theme][value=${root.dataset.theme}]`).checked = true;
load("verano");
mix();
paintBar();
setPlaying(!calm.matches);

$("#share").onclick = async () => {
  const data = {title: "TSuki", text: "TSuki: YouTube Music sin anuncios en Android, con letras palabra por palabra.", url: "https://github.com/sebaxxfxz/TSuki"};
  try {
    if (navigator.share) return await navigator.share(data);
    await navigator.clipboard.writeText(data.url);
    snack("Enlace copiado");
  } catch (error) {
    if (error.name !== "AbortError") snack("No se pudo compartir. Copia el enlace: " + data.url);
  }
};
$$("[data-apk]").forEach(a => a.addEventListener("click", () => {
  if (a.href.endsWith(".apk")) snack("Descargando. Al terminar, abre el archivo para instalar TSuki.");
}));

fetch("https://api.github.com/repos/sebaxxfxz/TSuki/releases/latest").then(r => r.ok ? r.json() : Promise.reject()).then(rel => {
  $("[data-version]").textContent = `Versión ${rel.tag_name}.`;
  $$("[data-apk]").forEach(a => {
    const file = rel.assets.find(f => f.name.endsWith(`-full-${a.dataset.apk}.apk`));
    if (!file) return;
    a.href = file.browser_download_url;
    const size = a.querySelector("em");
    if (size) size.textContent = `${Math.round(file.size / 1048576)} MB`;
  });
}).catch(() => {});
