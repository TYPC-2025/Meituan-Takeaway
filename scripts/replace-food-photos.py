from pathlib import Path
import json,shutil,urllib.parse
from PIL import Image,ImageOps,ImageDraw,ImageFont,ImageEnhance
import qrcode
from bs4 import BeautifulSoup
root=Path(__file__).resolve().parents[1];a=root/'app/src/main/assets';res=root/'app/src/main/res';src=root/'assets-source'
fontpath='C:/Windows/Fonts/msyh.ttc'
def font(n):return ImageFont.truetype(fontpath,n)
photos={k:Image.open(src/(k+'.jpg')).convert('RGB') for k in ['kung_pao_chicken','tomato_egg','beef_rice','bento','noodles']}
for k in ['kung_pao_chicken','tomato_egg','beef_rice']:ImageOps.fit(photos[k],(640,640)).save(a/f'foods/{k}.png')
for name,k in [('home_cooking','kung_pao_chicken'),('lunch_box','bento'),('noodle_shop','noodles')]:ImageOps.fit(photos[k],(640,640)).save(a/f'shops/{name}.png')
for i,(k,title,subtitle) in enumerate([('kung_pao_chicken','美味家常菜','宫保鸡丁 · 番茄鸡蛋'),('bento','暖心便当','现做套餐 · 热饭热菜'),('noodles','小巷面馆','店铺推荐 · 一碗好面')],1):
 im=Image.new('RGB',(1200,400),'#fff4d5'); im.paste(ImageOps.fit(photos[k],(700,400)),(500,0));d=ImageDraw.Draw(im);d.text((38,85),title,font=font(62),fill='#392316');d.text((40,185),subtitle,font=font(25),fill='#735039');d.rounded_rectangle((40,255,260,315),radius=20,fill='#f6be28');d.text((65,263),'进店选购',font=font(32),fill='#392316');im.save(a/f'banners/banner_{i}.png')
# Login background is a real food photo, with sufficient contrast behind existing form.
bg=Image.new('RGB',(1080,2280),'#fff9ec');bg.paste(ImageOps.fit(photos['kung_pao_chicken'],(1080,700)),(0,1580));bg.save(res/'drawable-hdpi/bg.png')
# No merchant/payment URL or unknown personal collection code.
qrcode.make('MEITUAN_DEMO_ONLY_NO_PAYMENT').save(res/'drawable-hdpi/qr_code.png')
f=res/'layout/qr_code.xml';s=f.read_text(encoding='utf-8').replace('请扫描下方二维码进行支付','模拟支付演示码（不收款）').replace('android:scaleType="fitXY"','android:scaleType="fitCenter"');f.write_text(s,encoding='utf-8')
for f in [a/'shop_list_data.json',root/'server/site/order/shop_list_data.json']:
 data=json.loads(f.read_text(encoding='utf-8'));offline=f.parent==a
 for shop in data:shop['shopNotice']='菜品照片仅展示对应品类，具体出品以店铺为准'
 f.write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf-8')
for folder in ['shops','foods','banners']:shutil.copytree(a/folder,root/'server/site/order/img'/folder,dirs_exist_ok=True)
# Attribution bundled in APK and published alongside server images.
entries=[('kung_pao_chicken','Kung-pao-shanghai.jpg','3.0'),('tomato_egg','番茄炒蛋2.PNG','4.0'),('beef_rice','Gyuu-don_001.jpg','CC0'),('bento','Bento_box_from_a_grocery_store.jpg','4.0'),('noodles','Lanzhou_La_Mian.jpg','4.0')]
lines=['# 图片来源与授权','', '照片按原作品许可使用；裁切、缩放、添加广告文字均为本项目修改。对应衍生图片沿用原 CC BY-SA 许可。','']
for key,name,license in entries:
 html=src/(name.rsplit('.',1)[0]+'.html');soup=BeautifulSoup(html.read_text(encoding='utf-8'),'html.parser');node=soup.find(id='fileinfotpl_aut');author=node.parent.get_text(' ',strip=True).removeprefix('Author ')
 url='https://commons.wikimedia.org/wiki/File:'+urllib.parse.quote(name)
 lic='https://creativecommons.org/publicdomain/zero/1.0/' if license=='CC0' else f'https://creativecommons.org/licenses/by-sa/{license}/'
 lines.extend([f'## {key}',f'- 作者：{author}',f'- 来源：{url}',f'- 许可：{lic}',''])
text='\n'.join(lines)
(root/'docs/image-sources.md').write_text(text,encoding='utf-8');(a/'image-sources.md').write_text(text,encoding='utf-8');(root/'server/site/order/image-sources.md').write_text(text,encoding='utf-8')
