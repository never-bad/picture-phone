/* 亲情视频电话 Demo · 假数据与共享状态（localStorage） */
(function(){
const KEY='qqsp_demo_v4';

const DEFAULT_STATE={
  version:3,
  settings:{autoAnswer:true,autoSpeaker:true,passcode:'1234'},
  contacts:[
    {id:'c1',name:'大孙子',whitelist:true,enabled:true,photo:'assets/photos/grandson.jpg'},
    {id:'c2',name:'大儿子',whitelist:true,enabled:true,photo:'assets/photos/son.jpg'},
    {id:'c3',name:'女儿',whitelist:false,enabled:false,photo:'assets/photos/daughter.jpg'},
    {id:'c4',name:'老同事',whitelist:false,enabled:true,photo:'assets/photos/son.jpg'}
  ],
  photos:[
    {id:'p1',src:'assets/photos/grandson.jpg',contact:'c1',album:false},
    {id:'p2',src:'assets/photos/son.jpg',contact:'c2',album:false},
    {id:'p3',src:'assets/photos/family.jpg',contact:null,album:true},
    {id:'p4',src:'assets/photos/daughter.jpg',contact:'c3',album:false},
    {id:'p5',src:'assets/photos/daughter.jpg',contact:null,album:true},
    {id:'p6',src:'assets/photos/grandson.jpg',contact:null,album:true}
  ],
  /* layout：平板上的排列（引用照片库 id，管理端拖拽编排后保存生效） */
  layout:{dial:['p1','p2'],album:['p3','p5','p6'],sizes:{}},
  device:{online:true,lastSeen:Date.now(),commands:[]},
  /* flags 仅用于演示模拟，真实产品不存在 */
  flags:{failNext:false,incoming:null,theme:'dark'}
};

function load(){
  try{
    const raw=localStorage.getItem(KEY);
    if(raw) return JSON.parse(raw);
  }catch(e){}
  return JSON.parse(JSON.stringify(DEFAULT_STATE));
}
function save(){localStorage.setItem(KEY,JSON.stringify(S))}
let S=load();

window.Demo={
  S,
  save,
  reset(){localStorage.removeItem(KEY);S=load();save()},
  bumpVersion(){S.version++;S.device.lastSeen=Date.now();save();return S.version},
  enabledContacts(){return S.contacts.filter(c=>c.enabled)},
  /* 从本机选一张图片并压缩为 dataURL（演示环境模拟真实上传） */
  pickImage(cb){
    const inp=document.createElement('input');
    inp.type='file';inp.accept='image/*';
    inp.onchange=()=>{
      const f=inp.files[0];if(!f)return;
      const img=new Image();
      img.onload=()=>{
        const max=1280,sc=Math.min(1,max/Math.max(img.width,img.height));
        const cv=document.createElement('canvas');
        cv.width=Math.round(img.width*sc);cv.height=Math.round(img.height*sc);
        cv.getContext('2d').drawImage(img,0,0,cv.width,cv.height);
        cb(cv.toDataURL('image/jpeg',0.82));
      };
      img.src=URL.createObjectURL(f);
    };
    inp.click();
  },
  contactById(id){return S.contacts.find(c=>c.id===id)},
  photoById(id){return S.photos.find(p=>p.id===id)},
  /* 上半部拨打网格：布局里的电话类照片（家人被停用则该照片不上墙） */
  wallPhotos(){
    return S.layout.dial.map(id=>this.photoById(id)).filter(p=>{
      if(!p) return false;
      const c=p.contact?this.contactById(p.contact):null;
      return c&&c.enabled;
    });
  },
  /* 底部相册带：布局里的相册类照片 */
  albumPhotos(){return S.layout.album.map(id=>this.photoById(id)).filter(Boolean)},
  placedIds(){return [...S.layout.dial,...S.layout.album]},
  /* 消费一次待处理的模拟来电（照片墙轮询调用） */
  takeIncoming(){
    const v=S.flags.incoming;
    if(v){S.flags.incoming=null;save()}
    return v;
  },
  toast(msg){
    let t=document.querySelector('.toast');
    if(!t){t=document.createElement('div');t.className='toast';document.body.appendChild(t)}
    t.textContent=msg;t.classList.add('show');
    clearTimeout(t._h);t._h=setTimeout(()=>t.classList.remove('show'),2400);
  },
  fmtTime(ts){
    const d=new Date(ts),p=n=>String(n).padStart(2,'0');
    return `${d.getMonth()+1}月${d.getDate()}日 ${p(d.getHours())}:${p(d.getMinutes())}`;
  },
  isStale(){return Date.now()-S.device.lastSeen>12*3600*1000}
};
})();
