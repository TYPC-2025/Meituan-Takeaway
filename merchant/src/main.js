import { createApp, ref, computed, onMounted, onUnmounted } from 'vue';
import './style.css';

createApp({
setup() {
 const token=ref(sessionStorage.getItem('merchant-token')||''), account=ref('merchant1'),password=ref(''),shops=ref([]),shopId=ref(0),tab=ref('orders');
 const orders=ref([]),products=ref([]),selected=ref(null),filter=ref('PAID'),page=ref(0),total=ref(0),busy=ref(false),error=ref(''),notice=ref(''),updated=ref('');
 const reservation=ref({}),settings=ref({}),rejectOrder=ref(null),rejectReason=ref(''),loaded=ref(false);
 const names={PENDING_PAYMENT:'待支付',RESERVED:'已预约',PAID:'待接单',ACCEPTED:'已接单',PREPARING:'制作中',READY:'待取餐',REJECTED:'已拒单',CANCELLED:'已取消',CLOSED:'已关闭',COMPLETED:'已完成',DELIVERING:'配送中'};
 const filters=[['RESERVED','预约待备餐'],['PAID','待接单'],['ACCEPTED','已接单'],['PREPARING','制作中'],['READY','待取餐'],['DELIVERING','配送中'],['ALL','全部订单'],['HISTORY','历史 / 异常']];
 const current=computed(()=>shops.value.find(s=>s.id===Number(shopId.value))||{});
 let generation=0,timer;
 async function api(path,method='GET',body) {
  const response=await fetch('/api/v1/'+path,{method,headers:{'Content-Type':'application/json',...(token.value?{Authorization:'Bearer '+token.value}:{})},body:body===undefined?undefined:JSON.stringify(body)});
  const data=await response.json();
  if(!response.ok){if(response.status===401){token.value='';sessionStorage.removeItem('merchant-token');loaded.value=false;generation++;}throw new Error(data.message||'操作失败');}
  return data;
 }
 async function guard(work){if(busy.value)return;busy.value=true;error.value='';notice.value='';try{await work();}catch(e){error.value=e.message;}finally{busy.value=false;}}
 function fillSettings(){const s=current.value;reservation.value={enabled:!!s.supports_reservation,days:s.reservation_days,leadMinutes:s.reservation_lead_minutes,capacity:s.reservation_capacity,prepMinutes:s.reservation_prep_minutes,cancelCutoffMinutes:s.reservation_cutoff_minutes};settings.value={operatingStatus:s.operating_status,openTime:s.open_time,closeTime:s.close_time,offerPrice:String(s.offer_price),deliveryFee:String(s.delivery_fee)};}
 async function refresh(quiet=false){
  if(!token.value||!loaded.value)return;
  const request=++generation,whichShop=shopId.value,whichTab=tab.value;
  try{
   if(whichTab==='orders'){
    const data=await api(`merchant/orders?shopId=${whichShop}&status=${filter.value}&page=${page.value}&size=10`);
    if(request!==generation)return;
    orders.value=data.items;total.value=data.total;
    if(selected.value){const detail=await api('merchant/orders/'+selected.value.orderId);if(request===generation)selected.value=detail;}
   }else if(whichTab==='products'){
    const data=await api('merchant/products?shopId='+whichShop);if(request!==generation)return;
    products.value=data.map(p=>({...p,price:String(p.price),onSale:!!p.on_sale,skus:p.skus.map(s=>({...s,expectedStock:s.stock,maxQuantity:s.max_quantity}))}));
   }
   if(request===generation){updated.value=new Date().toLocaleTimeString('zh-CN');if(quiet)error.value='';}
  }catch(e){if(request===generation)error.value=e.message;}
 }
 async function enter(){shops.value=await api('merchant/shops');shopId.value=shops.value[0].id;loaded.value=true;fillSettings();await refresh();}
 async function login(){await guard(async()=>{const data=await api('merchant/auth/login','POST',{account:account.value,password:password.value});token.value=data.token;sessionStorage.setItem('merchant-token',data.token);password.value='';await enter();});}
 async function logout(){await guard(async()=>{try{await api('auth/logout','POST',{});}finally{token.value='';sessionStorage.removeItem('merchant-token');loaded.value=false;selected.value=null;generation++;}});}
 async function changeShop(){selected.value=null;page.value=0;generation++;fillSettings();await refresh();}
 async function changeTab(value){tab.value=value;selected.value=null;page.value=0;generation++;fillSettings();await refresh();}
 async function changeFilter(value){filter.value=value;page.value=0;selected.value=null;await refresh();}
 async function open(order){await guard(async()=>{selected.value=await api('merchant/orders/'+order.orderId);});}
 async function action(order,kind){await guard(async()=>{
  const result=await api(`merchant/orders/${order.orderId}/${kind}`,'POST',{});
  if(selected.value)selected.value=result;notice.value=kind==='accept'?'接单成功':kind==='ready'?'已出餐，等待骑手取餐':'已开始制作';await refresh();
 });}
 async function reject(){if(!rejectReason.value.trim()){error.value='请填写拒单原因';return;}await guard(async()=>{
  await api('merchant/orders/'+rejectOrder.value.orderId+'/reject','POST',{reason:rejectReason.value.trim()});rejectOrder.value=null;rejectReason.value='';notice.value='已拒单并模拟退款，未发生真实资金退回';await refresh();
 });}
 async function saveProduct(p){await guard(async()=>{await api('merchant/products/'+p.id,'PUT',{name:p.name,price:p.price,onSale:p.onSale});notice.value='商品已保存，用户刷新首页后可见';await refresh();});}
 async function saveStock(s){await guard(async()=>{await api('merchant/skus/'+s.id,'PUT',{stock:Number(s.stock),expectedStock:s.expectedStock,maxQuantity:Number(s.maxQuantity),enabled:!!s.enabled});notice.value='规格库存已保存';await refresh();});}
 async function saveReservation(){await guard(async()=>{await api('merchant/shops/'+shopId.value+'/reservation','PUT',reservation.value);shops.value=await api('merchant/shops');fillSettings();notice.value='预约设置已保存';});}
 async function saveSettings(){await guard(async()=>{await api('merchant/shops/'+shopId.value+'/settings','PUT',settings.value);shops.value=await api('merchant/shops');fillSettings();notice.value='营业设置已保存';});}
 onMounted(async()=>{
  if(token.value)await guard(enter);
  timer=setInterval(()=>{if(loaded.value&&tab.value==='orders'&&!busy.value&&!rejectOrder.value&&!document.hidden)refresh(true);},5000);
 });
 onUnmounted(()=>clearInterval(timer));
 return {token,account,password,shops,shopId,tab,orders,products,selected,filter,page,total,busy,error,notice,updated,settings,reservation,rejectOrder,rejectReason,loaded,names,filters,current,login,logout,changeShop,changeTab,changeFilter,refresh,open,action,reject,saveProduct,saveStock,saveSettings,saveReservation};
},
template:`
<div v-if="!loaded" class="login-shell">
 <section class="intro"><div class="brand">食刻 <span>MERCHANT</span></div><div><p class="eyebrow">每一单，都准时出餐</p><h1>好生意，<br>从这里开始。</h1><p>订单、菜单与营业管理，一个工作台掌握。</p></div><small>本地商家演示系统 · 真实支付与配送尚未接入</small></section>
 <section class="login-panel"><form @submit.prevent="login"><p class="eyebrow">欢迎回来</p><h2>登录商家工作台</h2><p class="muted">使用与店铺绑定的商家账号登录</p><label>商家账号<input v-model="account" autocomplete="username" required placeholder="merchant1"></label><label>登录密码<input v-model="password" autocomplete="current-password" type="password" required placeholder="请输入密码"></label><p v-if="error" class="error" role="alert">{{error}}</p><button class="primary wide" :disabled="busy">{{busy?'正在登录…':'进入工作台 →'}}</button><div class="demo-tip">本地演示：merchant1 / 123456<br>merchant2、merchant3 分别对应其他店铺</div></form></section>
</div>
<div v-else class="workspace">
 <aside><div class="brand">食刻 <span>商家版</span></div><p class="eyebrow">工作空间</p><button v-for="item in [['orders','订单工作台'],['products','商品管理'],['settings','营业设置']]" :class="{nav:true,active:tab===item[0]}" @click="changeTab(item[0])" :disabled="busy">{{item[1]}}</button><a href="/merchant/delivery.html" class="delivery-link" target="_blank">配送调度 / 骑手入口 ↗</a><a href="/merchant/support.html" class="delivery-link" target="_blank">售后审核 / 店铺评价 ↗</a><div class="aside-bottom"><span class="live-dot"></span> 本地演示环境<p>支付与退款均为模拟</p><button class="ghost" @click="logout" :disabled="busy">退出登录</button></div></aside>
 <main><header><div><p class="eyebrow">商家中心 / {{tab==='orders'?'订单':tab==='products'?'商品':'营业'}}</p><h1>{{tab==='orders'?'订单工作台':tab==='products'?'商品管理':'营业设置'}}</h1></div><select aria-label="当前店铺" v-model.number="shopId" @change="changeShop" :disabled="busy"><option v-for="s in shops" :value="s.id">{{s.name}}</option></select></header>
 <div class="banner"><span>本地演示</span> 支付与退款仅模拟；骑手取餐、配送和送达进度已接入。</div>
 <p v-if="error" class="error" role="alert">{{error}}</p><p v-if="notice" class="success" role="status">{{notice}}</p>
 <template v-if="tab==='orders'">
  <div class="toolbar"><div class="filters"><button v-for="f in filters" :class="{chip:true,chosen:filter===f[0]}" @click="changeFilter(f[0])" :disabled="busy">{{f[1]}}</button></div><button class="ghost" @click="refresh()" :disabled="busy">刷新订单</button></div>
  <div class="list-meta">共 {{total}} 笔 · 每 5 秒自动刷新 <span>最近更新 {{updated||'—'}}</span></div>
  <div v-if="!orders.length" class="empty"><div>☷</div><h2>当前没有{{filter==='PAID'?'待接单':''}}订单</h2><p>用户在 Android 端下单并模拟支付后，订单会出现在这里。</p></div>
  <article v-for="order in orders" :key="order.orderId" class="order-card"><div class="card-top"><div><strong>#{{order.orderId}}</strong><span class="order-no">{{order.orderNo}}</span></div><span :class="['badge',order.status]">{{names[order.status]||order.status}}</span></div><p v-if="order.reservationStart" class="demo-tip">预约预计送达 {{order.reservationStart}} – {{order.reservationEnd}} · 计划备餐 {{order.reservationPrepAt}}（北京时间）</p><div class="order-body"><div class="food-lines"><div v-for="item in order.items"><strong>{{item.name}} × {{item.quantity}}</strong><span>{{item.selectionText}}</span></div></div><div class="customer"><strong>{{order.contactName}} · {{order.phone}}</strong><p>{{order.address}}</p><p :class="{remark:order.remark}">备注：{{order.remark||'无'}}</p></div></div><footer><span class="muted">下单 {{order.createdAt}} · 应付 <b class="amount">￥{{order.total}}</b></span><div class="actions"><button class="ghost" @click="open(order)" :disabled="busy">订单详情</button><button v-if="order.status==='PAID'" class="danger" @click="rejectOrder=order;rejectReason=''" :disabled="busy">拒单</button><button v-if="order.status==='PAID'" class="primary" @click="action(order,'accept')" :disabled="busy">接单</button><button v-if="order.status==='ACCEPTED'" class="primary" @click="action(order,'start-preparing')" :disabled="busy">开始制作</button><button v-if="order.status==='PREPARING'" class="primary" @click="action(order,'ready')" :disabled="busy">确认已出餐</button></div></footer></article>
  <div class="pagination"><button class="ghost" :disabled="page===0||busy" @click="page--;refresh()">上一页</button><span>第 {{page+1}} 页</span><button class="ghost" :disabled="(page+1)*10>=total||busy" @click="page++;refresh()">下一页</button></div>
 </template>
 <template v-if="tab==='products'"><p class="muted">编辑现有商品的价格、上下架状态及规格库存。库存为当前可售余量；下单预占后库存会减少。</p><article v-for="p in products" class="product-card"><form @submit.prevent="saveProduct(p)" class="product-form"><label>商品名称<input v-model="p.name" required maxlength="120"></label><label>基础价格<input v-model="p.price" type="number" min="0.01" max="999999.99" step="0.01" required></label><label class="check"><input v-model="p.onSale" type="checkbox">上架销售</label><button class="primary" :disabled="busy">保存商品</button></form><form v-for="s in p.skus" @submit.prevent="saveStock(s)" class="sku-row"><strong>{{s.name}} <small>加价 ￥{{s.extra_price}}</small></strong><label>可售库存<input v-model="s.stock" type="number" min="0" max="1000000" required></label><label>单次限购<input v-model="s.maxQuantity" type="number" min="1" max="999" required></label><label class="check"><input v-model="s.enabled" type="checkbox">启用</label><button class="ghost" :disabled="busy">保存规格</button></form></article></template>
 <form v-if="tab==='settings'" @submit.prevent="saveSettings" class="settings-card"><h2>{{current.name}}</h2><label>营业状态<select v-model="settings.operatingStatus"><option value="OPEN">按营业时间接单</option><option value="REST">休息中</option><option value="PAUSED">暂停接单</option></select></label><div class="two-col"><label>开始营业<input type="time" v-model="settings.openTime" required></label><label>结束营业<input type="time" v-model="settings.closeTime" required></label></div><p class="muted">开始与结束相同表示全天营业；支持跨午夜时段。</p><div class="two-col"><label>起送价（元）<input v-model="settings.offerPrice" type="number" min="0" max="9999.99" step="0.01" required></label><label>配送费（元）<input v-model="settings.deliveryFee" type="number" min="0" max="9999.99" step="0.01" required></label></div><button class="primary" :disabled="busy">保存营业设置</button></form>
 <form v-if="tab==='settings'" @submit.prevent="saveReservation" class="settings-card"><h2>预约配送</h2><label class="check"><input type="checkbox" v-model="reservation.enabled">允许预约预计送达</label><div class="two-col"><label>可预约天数（含今天）<input type="number" v-model.number="reservation.days" min="1" max="14" required></label><label>每时段容量<input type="number" v-model.number="reservation.capacity" min="1" max="1000" required></label><label>最短提前分钟<input type="number" v-model.number="reservation.leadMinutes" min="30" max="10080" required></label><label>备餐提前分钟<input type="number" v-model.number="reservation.prepMinutes" min="5" max="720" required></label><label>取消截止提前分钟<input type="number" v-model.number="reservation.cancelCutoffMinutes" min="0" max="10080" required></label></div><p class="muted">时段为30分钟，必须在营业时间内；模拟支付预约在计划备餐时进入待接单。提前下单时间须不小于备餐及取消提前时间。</p><button class="primary" :disabled="busy">保存预约设置</button></form>
 </main>
</div>
<div v-if="selected" class="overlay" @click.self="selected=null"><section class="detail"><div class="card-top"><h2>订单 #{{selected.orderId}}</h2><button class="ghost" @click="selected=null">关闭</button></div><p>{{selected.orderNo}}</p><span class="badge">{{names[selected.status]}}</span><h3>商品明细</h3><p v-for="item in selected.items">{{item.name}} · {{item.selectionText}} ×{{item.quantity}} <b>￥{{item.lineTotal}}</b></p><h3>收货与费用</h3><p>{{selected.contactName}} · {{selected.phone}}<br>{{selected.address}}</p><p>备注：{{selected.remark||'无'}}</p><p>商品 ￥{{selected.subtotal}} + 包装 ￥{{selected.packagingFee}} + 配送 ￥{{selected.deliveryFee}} − 优惠 ￥{{selected.discount}}</p><h2>应付 ￥{{selected.total}}</h2><p v-if="selected.paymentMode==='SIMULATED'" class="demo-tip">模拟支付订单，未实际扣款</p><p v-if="selected.rejectReason" class="error">拒单原因：{{selected.rejectReason}}<br>模拟退款已记录，未发生真实资金退回</p><h3>操作记录（北京时间）</h3><p v-for="log in selected.logs" class="log"><strong>{{names[log.status]||log.status}}</strong> · {{log.createdAt}}<br>{{log.reason}}<br><small>{{log.actorRole}} {{log.actorId==='null'?'':log.actorId}}</small></p></section></div>
<div v-if="rejectOrder" class="overlay"><form class="reject-dialog" @submit.prevent="reject"><h2>拒绝订单 #{{rejectOrder.orderId}}</h2><p>仅支持模拟支付订单。确认后记录模拟退款，并恢复商品库存。</p><label>拒单原因<textarea v-model="rejectReason" maxlength="150" required placeholder="例如：原料不足，暂时无法制作"></textarea></label><p v-if="error" class="error">{{error}}</p><div class="actions"><button type="button" class="ghost" @click="rejectOrder=null" :disabled="busy">返回</button><button class="danger" :disabled="busy">确认拒单并模拟退款</button></div></form></div>
`
}).mount('#app');
