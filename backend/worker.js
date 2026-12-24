// Sivam wallpapers API + admin page.
// Bindings: DB (D1 sivam-walls), IMAGES (Workers KV sivam-images), secret ADMIN_KEY.
// Images live in KV, not R2: KV is in the free plan and can never bill (over a limit it just errors).
//
// Anyone can upload from the app; nothing is public until the admin approves it.
// status: pending -> live (approved) | removed;  live <-> hidden;  3 reports send a live one back to pending.
//
// Public:
//   GET  /api/walls              live wallpapers, newest first
//   GET  /img/thumb/<id>.jpg     360px wide thumbnail (live only, or ?k=<admin key>)
//   GET  /img/full/<id>.jpg      full image, long side <= 2560
//   POST /api/upload             multipart: full, thumb, w, h, category, title, name, device, rights=yes
//   GET  /api/mine?device=...    this phone's uploads and their status
//   POST /api/report             {id, device}
// Admin (header X-Admin-Key):
//   GET  /admin                  review queue, upload (single or bulk), library
//   GET  /admin/api/list
//   POST /admin/api/upload       same as public upload but goes live at once
//   POST /admin/api/approve      {id}
//   POST /admin/api/hide         {id}  live <-> hidden
//   POST /admin/api/remove       {id}  deletes the images, uploader sees "removed"

const CATEGORIES = ["shiva", "lingam", "nataraja", "temple", "kailash", "quotes"];
const DEVICE_DAILY = 5;      // uploads per phone per day
const IP_DAILY = 15;         // uploads per network per day
const REPORTS_TO_REVIEW = 3; // reports that send a live wallpaper back to review

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    const p = url.pathname;
    try {
      if (req.method === "GET" && p === "/api/walls") return walls(env);
      if (req.method === "GET" && p.startsWith("/img/")) return image(env, p, url, req);
      if (req.method === "POST" && p === "/api/upload") return upload(req, env, false);
      if (req.method === "GET" && p === "/api/mine") return mine(env, url);
      if (req.method === "POST" && p === "/api/report") return report(req, env);
      if (req.method === "GET" && (p === "/admin" || p === "/admin/")) return html(ADMIN_PAGE);
      if (p.startsWith("/admin/api/")) {
        if (!authed(req.headers.get("x-admin-key"), env)) return json({ error: "wrong key" }, 401);
        if (req.method === "GET" && p === "/admin/api/list") return list(env);
        if (req.method === "POST" && p === "/admin/api/upload") return upload(req, env, true);
        if (req.method === "POST" && p === "/admin/api/approve") return setStatus(req, env, "approve");
        if (req.method === "POST" && p === "/admin/api/hide") return setStatus(req, env, "hide");
        if (req.method === "POST" && p === "/admin/api/remove") return removeWall(req, env);
      }
      if (p === "/") return new Response("Sivam API", { headers: { "content-type": "text/plain" } });
      return json({ error: "not found" }, 404);
    } catch (e) {
      return json({ error: String(e && e.message || e) }, 500);
    }
  },
};

function json(o, status = 200, extra = {}) {
  return new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json; charset=utf-8", ...extra } });
}
function html(s) {
  return new Response(s, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } });
}

function authed(got, env) {
  got = got || "";
  const want = env.ADMIN_KEY || "";
  if (!want || got.length !== want.length) return false;
  let diff = 0;
  for (let i = 0; i < want.length; i++) diff |= got.charCodeAt(i) ^ want.charCodeAt(i);
  return diff === 0;
}

const validId = (s) => /^[a-z0-9]{6,32}$/.test(s);
const validDevice = (s) => /^[a-z0-9-]{16,40}$/.test(s);

async function ipHash(req, env) {
  const ip = req.headers.get("cf-connecting-ip") || "";
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(ip + "|" + (env.ADMIN_KEY || "")));
  return [...new Uint8Array(d)].slice(0, 8).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function walls(env) {
  const { results } = await env.DB.prepare(
    "SELECT id, title, category, w, h, created_at, by_name FROM walls WHERE status = 'live' ORDER BY created_at DESC LIMIT 1000"
  ).all();
  return json({ walls: results, now: Date.now() }, 200, { "cache-control": "public, max-age=300" });
}

async function image(env, p, url, req) {
  const m = p.match(/^\/img\/(thumb|full)\/([a-z0-9]{6,32})\.jpg$/);
  if (!m) return json({ error: "bad path" }, 404);
  const admin = authed(url.searchParams.get("k"), env);
  if (!admin) {
    const row = await env.DB.prepare("SELECT status FROM walls WHERE id = ?").bind(m[2]).first();
    if (!row || row.status !== "live") return json({ error: "not found" }, 404);
  }
  // cacheTtl keeps hot images at the edge so KV reads stay low
  const body = await env.IMAGES.get(`${m[1]}/${m[2]}.jpg`, { type: "arrayBuffer", cacheTtl: 86400 });
  if (!body) return json({ error: "not found" }, 404);
  return new Response(body, {
    headers: { "content-type": "image/jpeg", "cache-control": admin ? "private, no-store" : "public, max-age=31536000, immutable" },
  });
}

function newId() {
  const t = Date.now().toString(36);
  const r = Array.from(crypto.getRandomValues(new Uint8Array(5)), (b) => (b % 36).toString(36)).join("");
  return t + r;
}

function cleanText(v, max) {
  return String(v || "").replace(/[\u0000-\u001f\u007f<>]/g, "").trim().slice(0, max);
}

async function upload(req, env, asAdmin) {
  const form = await req.formData();
  const full = form.get("full");
  const thumb = form.get("thumb");
  if (!(full instanceof File) || !(thumb instanceof File)) return json({ error: "full and thumb files are required" }, 400);
  if (full.size > (asAdmin ? 6 : 4) * 1024 * 1024) return json({ error: "image too big after resizing" }, 400);
  if (thumb.size > 300 * 1024) return json({ error: "thumbnail too big" }, 400);
  const w = parseInt(form.get("w"), 10), h = parseInt(form.get("h"), 10);
  if (!(w > 0 && h > 0)) return json({ error: "missing size" }, 400);
  if (!asAdmin && (h < w || w < 540 || h < 900)) return json({ error: "needs a portrait photo, at least 540 x 900" }, 400);
  let category = String(form.get("category") || "shiva");
  if (!CATEGORIES.includes(category)) category = "shiva";
  const title = cleanText(form.get("title"), 80);
  let name = "", device = "", ip = "";
  if (!asAdmin) {
    if (String(form.get("rights")) !== "yes") return json({ error: "please confirm you have the right to share this photo" }, 400);
    device = String(form.get("device") || "");
    if (!validDevice(device)) return json({ error: "bad device" }, 400);
    name = cleanText(form.get("name"), 30);
    ip = await ipHash(req, env);
    const since = Date.now() - 86400000;
    const byDev = await env.DB.prepare("SELECT COUNT(*) AS n FROM walls WHERE by_device = ? AND created_at > ?").bind(device, since).first();
    if (byDev.n >= DEVICE_DAILY) return json({ error: "limit", message: `You can upload ${DEVICE_DAILY} a day. Please try tomorrow.` }, 429);
    const byIp = await env.DB.prepare("SELECT COUNT(*) AS n FROM walls WHERE ip_hash = ? AND created_at > ?").bind(ip, since).first();
    if (byIp.n >= IP_DAILY) return json({ error: "limit", message: "Too many uploads from this network today. Please try tomorrow." }, 429);
  } else {
    name = cleanText(form.get("name"), 30);
  }
  const id = newId();
  await env.IMAGES.put(`full/${id}.jpg`, await full.arrayBuffer());
  await env.IMAGES.put(`thumb/${id}.jpg`, await thumb.arrayBuffer());
  const status = asAdmin ? "live" : "pending";
  await env.DB.prepare(
    "INSERT INTO walls (id, title, category, w, h, bytes, created_at, live, status, by_name, by_device, ip_hash, reports) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)"
  ).bind(id, title, category, w, h, full.size, Date.now(), asAdmin ? 1 : 0, status, name, device, ip).run();
  return json({ ok: true, id, status });
}

async function mine(env, url) {
  const device = String(url.searchParams.get("device") || "");
  if (!validDevice(device)) return json({ error: "bad device" }, 400);
  const { results } = await env.DB.prepare(
    "SELECT id, title, category, status, created_at FROM walls WHERE by_device = ? ORDER BY created_at DESC LIMIT 50"
  ).bind(device).all();
  return json({ walls: results.map((r) => ({ ...r, status: r.status === "hidden" ? "live" : r.status })) }, 200, { "cache-control": "no-store" });
}

async function report(req, env) {
  const { id, device } = await req.json();
  if (!validId(String(id)) || !validDevice(String(device))) return json({ error: "bad request" }, 400);
  const ins = await env.DB.prepare("INSERT OR IGNORE INTO reports (id, device, created_at) VALUES (?, ?, ?)").bind(id, device, Date.now()).run();
  if (ins.meta && ins.meta.changes > 0) {
    await env.DB.prepare("UPDATE walls SET reports = reports + 1 WHERE id = ?").bind(id).run();
    await env.DB.prepare("UPDATE walls SET status = 'pending', live = 0 WHERE id = ? AND status = 'live' AND reports >= ?").bind(id, REPORTS_TO_REVIEW).run();
  }
  return json({ ok: true });
}

async function list(env) {
  const { results } = await env.DB.prepare(
    "SELECT id, title, category, w, h, bytes, created_at, status, by_name, reports FROM walls WHERE status != 'removed' ORDER BY created_at DESC LIMIT 2000"
  ).all();
  return json({ walls: results });
}

async function setStatus(req, env, action) {
  const { id } = await req.json();
  const sid = String(id);
  if (action === "approve") {
    await env.DB.prepare("UPDATE walls SET status = 'live', live = 1, reports = 0 WHERE id = ?").bind(sid).run();
    await env.DB.prepare("DELETE FROM reports WHERE id = ?").bind(sid).run();
  } else {
    await env.DB.prepare(
      "UPDATE walls SET status = CASE status WHEN 'live' THEN 'hidden' WHEN 'hidden' THEN 'live' ELSE status END, live = CASE status WHEN 'hidden' THEN 1 ELSE 0 END WHERE id = ?"
    ).bind(sid).run();
  }
  return json({ ok: true });
}

async function removeWall(req, env) {
  const { id } = await req.json();
  const sid = String(id);
  await env.IMAGES.delete(`full/${sid}.jpg`);
  await env.IMAGES.delete(`thumb/${sid}.jpg`);
  await env.DB.prepare("UPDATE walls SET status = 'removed', live = 0 WHERE id = ?").bind(sid).run();
  return json({ ok: true });
}

const ADMIN_PAGE = `<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Sivam admin</title>
<style>
:root{--paper:#F3E3C3;--ink:#2B1D14;--red:#C8341E;--muted:#6B5A48;--rule:#D9C3A0;--leaf:#1F6B3F}
*{box-sizing:border-box}
body{margin:0;background:var(--paper);color:var(--ink);font:16px/1.45 Georgia,"Noto Serif Tamil",serif}
header{border-bottom:4px solid var(--red);padding:18px 22px 12px;display:flex;align-items:baseline;gap:14px;flex-wrap:wrap}
h1{margin:0;font-size:28px;color:var(--red)}
header small{color:var(--muted)}
main{max-width:1100px;margin:0 auto;padding:18px 22px 60px}
h2{font-size:20px;margin:28px 0 10px;border-bottom:1px solid var(--rule);padding-bottom:6px}
button,select,input{font:inherit;color:var(--ink)}
button{background:var(--paper);border:2px solid var(--ink);border-radius:6px;padding:8px 14px;cursor:pointer}
button.go{background:var(--red);border-color:#9E2614;color:var(--paper);font-weight:bold}
button:disabled{opacity:.5;cursor:default}
select,input[type=text],input[type=password]{border:1.5px solid var(--ink);border-radius:4px;padding:7px 9px;background:#FBF1DC}
#drop{border:2px dashed var(--ink);border-radius:8px;padding:34px 18px;text-align:center;background:#FBF1DC;cursor:pointer}
#drop.over{background:#F7D9C8;border-color:var(--red)}
#drop b{font-size:20px}
.row{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin:12px 0}
.queue{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:12px}
.item{border:1px solid var(--ink);border-radius:6px;background:#FBF1DC;overflow:hidden}
.item img{width:100%;aspect-ratio:9/16;object-fit:cover;display:block;background:var(--rule)}
.item .f{padding:8px;display:flex;flex-direction:column;gap:6px}
.item .f input,.item .f select{width:100%;padding:5px 7px;font-size:14px}
.st{font-size:13px;color:var(--muted)}
.st.ok{color:var(--leaf)} .st.err{color:var(--red)}
.item.hidden img{opacity:.35}
.flag{display:inline-block;background:var(--red);color:var(--paper);font-size:12px;border-radius:3px;padding:1px 6px;margin-left:4px}
.lib .act{display:flex;gap:6px} .lib .act button{padding:4px 8px;font-size:13px;flex:1}
#login{max-width:420px;margin:70px auto;padding:0 22px}
.bar{height:6px;background:var(--rule);border-radius:3px;overflow:hidden;flex:1;min-width:160px}
.bar i{display:block;height:100%;width:0;background:var(--red)}
</style></head><body>
<div id="login" hidden>
  <h1>Sivam admin</h1>
  <p>Enter the admin key.</p>
  <div class="row"><input id="key" type="password" style="flex:1"><button class="go" id="enter">Open</button></div>
  <p class="st err" id="loginErr"></p>
</div>
<div id="app" hidden>
<header><h1>Sivam admin</h1><small id="count"></small><span style="flex:1"></span><button id="logout">Lock</button></header>
<main>
  <h2 id="revH">Waiting for review</h2>
  <p class="st">Uploads from the app wait here. Approve puts it in everyone's app. Remove deletes it, and the uploader sees "removed".</p>
  <div class="queue lib" id="review"></div>

  <h2>Upload</h2>
  <div id="drop"><b>Drop one photo or a whole batch here</b><br><span class="st">or tap to pick. Portrait JPG/PNG/WebP, at least 720 x 1280. Big ones are resized to 2560 px.</span>
    <input id="files" type="file" accept="image/*" multiple hidden></div>
  <div class="row">
    <label>Category for new photos <select id="defCat"></select></label>
    <label><input type="checkbox" id="nameTitle" checked> Use file name as title</label>
  </div>
  <div class="row"><button class="go" id="upAll" disabled>Upload all</button><button id="clear" disabled>Clear list</button>
    <div class="bar"><i id="prog"></i></div><span class="st" id="progTxt"></span></div>
  <div class="queue" id="queue"></div>

  <h2>Live in the app</h2>
  <p class="st">Hide takes it out of the app for now, Show brings it back. Remove deletes it. Phones pick up changes within a few hours.</p>
  <div class="queue lib" id="lib"></div>
</main></div>
<script>
const CATS=[["shiva","Shiva"],["lingam","Lingam"],["nataraja","Nataraja"],["temple","Temple"],["kailash","Kailash"],["quotes","Quotes"]];
const $=s=>document.querySelector(s);
let KEY=localStorage.getItem("sivamKey")||"";
let queue=[];
function opts(sel){return CATS.map(([v,l])=>'<option value="'+v+'"'+(v===sel?' selected':'')+'>'+l+'</option>').join("")}
$("#defCat").innerHTML=opts("shiva");

async function api(path,opt={}){opt.headers=Object.assign({"x-admin-key":KEY},opt.headers||{});
  const r=await fetch(path,opt);const j=await r.json().catch(()=>({error:"bad reply"}));
  if(r.status===401){showLogin("Wrong key");throw new Error("auth")}
  if(!r.ok)throw new Error(j.error||r.status);return j}
function showLogin(err){$("#app").hidden=true;$("#login").hidden=false;$("#loginErr").textContent=err||""}
async function start(){if(!KEY)return showLogin();try{await loadLib();$("#login").hidden=true;$("#app").hidden=false}catch(e){if(e.message!=="auth")showLogin(e.message)}}
$("#enter").onclick=()=>{KEY=$("#key").value.trim();localStorage.setItem("sivamKey",KEY);start()};
$("#key").onkeydown=e=>{if(e.key==="Enter")$("#enter").click()};
$("#logout").onclick=()=>{localStorage.removeItem("sivamKey");KEY="";showLogin()};

const drop=$("#drop");
drop.onclick=()=>$("#files").click();
$("#files").onchange=e=>{add([...e.target.files]);e.target.value=""};
drop.ondragover=e=>{e.preventDefault();drop.classList.add("over")};
drop.ondragleave=()=>drop.classList.remove("over");
drop.ondrop=e=>{e.preventDefault();drop.classList.remove("over");add([...e.dataTransfer.files].filter(f=>f.type.startsWith("image/")))};

function titleFrom(name){return $("#nameTitle").checked?name.replace(/\\.[^.]+$/,"").replace(/[_-]+/g," ").trim().slice(0,80):""}
function add(files){
  for(const f of files){
    const it={file:f,url:URL.createObjectURL(f),cat:$("#defCat").value,title:titleFrom(f.name),state:"ready",msg:"Ready"};
    queue.push(it);
  }
  drawQueue();
}
function drawQueue(){
  const q=$("#queue");q.innerHTML="";
  queue.forEach((it,i)=>{
    const d=document.createElement("div");d.className="item";
    d.innerHTML='<img src="'+it.url+'"><div class="f"><input type="text" placeholder="Title (optional)"><select>'+opts(it.cat)+'</select><span class="st"></span></div>';
    const [inp,sel,st]=[d.querySelector("input"),d.querySelector("select"),d.querySelector(".st")];
    inp.value=it.title;inp.oninput=()=>it.title=inp.value;sel.onchange=()=>it.cat=sel.value;
    st.textContent=it.msg;st.className="st"+(it.state==="done"?" ok":it.state==="error"?" err":"");
    if(it.state==="done"){inp.disabled=sel.disabled=true}
    q.appendChild(d);
  });
  const waiting=queue.filter(i=>i.state==="ready"||i.state==="error").length;
  $("#upAll").disabled=!waiting;$("#upAll").textContent=waiting>1?"Upload all "+waiting:"Upload";
  $("#clear").disabled=!queue.length;
}
$("#clear").onclick=()=>{queue=queue.filter(i=>i.state==="uploading");drawQueue()};

function loadImg(url){return new Promise((ok,bad)=>{const im=new Image();im.onload=()=>ok(im);im.onerror=()=>bad(new Error("can't read this image"));im.src=url})}
function toJpeg(im,w,h,q){const c=document.createElement("canvas");c.width=w;c.height=h;const x=c.getContext("2d");x.imageSmoothingQuality="high";x.drawImage(im,0,0,w,h);
  return new Promise(ok=>c.toBlob(ok,"image/jpeg",q))}

async function prepare(it){
  const im=await loadImg(it.url);
  let w=im.naturalWidth,h=im.naturalHeight;
  if(h<w)throw new Error("Landscape photo, needs portrait");
  if(w<720||h<1280)throw new Error("Too small ("+w+"x"+h+")");
  const s=Math.min(1,2560/h);const fw=Math.round(w*s),fh=Math.round(h*s);
  const full=await toJpeg(im,fw,fh,0.88);
  const tw=360,th=Math.round(fh*360/fw);
  const thumb=await toJpeg(im,tw,th,0.8);
  return {full,thumb,w:fw,h:fh};
}

$("#upAll").onclick=async()=>{
  const todo=queue.filter(i=>i.state==="ready"||i.state==="error");
  $("#upAll").disabled=true;let done=0;
  for(const it of todo){
    it.state="uploading";it.msg="Uploading...";drawQueue();
    try{
      const p=await prepare(it);
      const fd=new FormData();fd.append("full",p.full,"full.jpg");fd.append("thumb",p.thumb,"thumb.jpg");
      fd.append("w",p.w);fd.append("h",p.h);fd.append("category",it.cat);fd.append("title",it.title||"");
      await api("/admin/api/upload",{method:"POST",body:fd});
      it.state="done";it.msg="Live";
    }catch(e){if(e.message==="auth")return;it.state="error";it.msg=e.message}
    done++;$("#prog").style.width=(done*100/todo.length)+"%";$("#progTxt").textContent=done+" / "+todo.length;drawQueue();
  }
  loadLib();
};

function card(w, buttons){
  const d=document.createElement("div");d.className="item"+(w.status==="hidden"?" hidden":"");
  const cat=(CATS.find(c=>c[0]===w.category)||["",w.category])[1];
  d.innerHTML='<img loading="lazy"><div class="f"><b style="font-size:14px"></b><span class="st"></span><div class="act"></div></div>';
  d.querySelector("img").src="/img/thumb/"+w.id+".jpg?k="+encodeURIComponent(KEY);
  d.querySelector("b").textContent=w.title||"(no title)";
  const st=d.querySelector(".st");
  st.textContent=cat+", "+(w.by_name?"by "+w.by_name+", ":"")+new Date(w.created_at).toLocaleDateString()+(w.status==="hidden"?", hidden":"");
  if(w.reports>0){const f=document.createElement("span");f.className="flag";f.textContent=w.reports+" report"+(w.reports>1?"s":"");st.appendChild(f)}
  const act=d.querySelector(".act");
  for(const [label,fn,cls] of buttons){const b=document.createElement("button");b.textContent=label;if(cls)b.className=cls;b.onclick=async()=>{b.disabled=true;try{await fn()}catch(e){alert(e.message)}loadLib()};act.appendChild(b)}
  return d;
}
const post=(path,id)=>api(path,{method:"POST",body:JSON.stringify({id})});
async function loadLib(){
  const j=await api("/admin/api/list");
  const pending=j.walls.filter(w=>w.status==="pending"), shown=j.walls.filter(w=>w.status!=="pending");
  const live=shown.filter(w=>w.status==="live").length;
  $("#count").textContent=pending.length+" to review, "+live+" live, "+(shown.length-live)+" hidden";
  $("#revH").textContent="Waiting for review ("+pending.length+")";
  const rev=$("#review");rev.innerHTML="";
  if(!pending.length){rev.innerHTML='<p class="st">Nothing waiting. New uploads from the app will show up here.</p>'}
  for(const w of pending) rev.appendChild(card(w,[["Approve",()=>post("/admin/api/approve",w.id),"go"],["Remove",async()=>{if(!confirm("Remove this upload?"))throw new Error("Cancelled");await post("/admin/api/remove",w.id)}]]));
  const lib=$("#lib");lib.innerHTML="";
  for(const w of shown) lib.appendChild(card(w,[[w.status==="live"?"Hide":"Show",()=>post("/admin/api/hide",w.id)],["Remove",async()=>{if(!confirm("Remove this wallpaper for good?"))throw new Error("Cancelled");await post("/admin/api/remove",w.id)}]]));
}
drawQueue();start();
</script></body></html>`;
