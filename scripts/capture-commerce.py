import subprocess,time,xml.etree.ElementTree as ET,re
adb=r'D:\SDK\platform-tools\adb.exe'
def run(*args):return subprocess.check_output([adb,*args]).decode('utf-8',errors='replace')
def ui():run('shell','uiautomator','dump','/sdcard/commerce-ui.xml');return ET.fromstring(run('shell','cat','/sdcard/commerce-ui.xml'))
def click(n):
 v=list(map(int,re.findall(r'\d+',n.get('bounds'))));run('shell','input','tap',str((v[0]+v[2])//2),str((v[1]+v[3])//2))
def tap(id):click(next(n for n in ui().iter('node') if n.get('resource-id')=='com.example.order:id/'+id))
def text(value):click(next(n for n in ui().iter('node') if value in n.get('text','')))
def type(id,value):tap(id);run('shell','input','text',value);run('shell','input','keyevent','4')
def shot(name):run('shell','screencap','-p','/sdcard/'+name+'.png');run('pull','/sdcard/'+name+'.png','screenshots/'+name+'.png')
run('shell','am','force-stop','com.example.order');run('shell','am','start','-n','com.example.order/.activity.LoginActivity');time.sleep(1);type('editText1','08192977');type('editText2','123456');tap('button1');time.sleep(3);tap('tv_shop_name');time.sleep(2);tap('btn_add_car');time.sleep(1);shot('commerce-specifications')
print([(n.get('text'),n.get('bounds')) for n in ui().iter('node') if n.get('class') in ['android.widget.RadioButton','android.widget.CheckBox']])
