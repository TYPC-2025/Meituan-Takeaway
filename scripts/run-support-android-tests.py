"""Run ordering/delivery/support Android regression on emulator-5554 with GPS fixtures.
AccountUiTest exercises SMS rate limits in a separate account workflow and is excluded.
"""
from pathlib import Path
import os,subprocess,time,sys
root=Path(__file__).resolve().parents[1];env=os.environ.copy();env['JAVA_HOME']=r'D:\Software\Java\temurin-11';env['ANDROID_SERIAL']='emulator-5554'
adb=r'D:\SDK\platform-tools\adb.exe'
subprocess.run([adb,'-s','emulator-5554','shell','input','keyevent','82'],check=True)
process=subprocess.Popen([str(root/'gradlew.bat'),'connectedDebugAndroidTest','--console=plain','-Pandroid.testInstrumentationRunnerArguments.notClass=com.example.order.AccountUiTest'],cwd=root,env=env)
try:
 count=0
 while process.poll() is None:
  subprocess.run([adb,'-s','emulator-5554','emu','geo','fix',str(121.4737+(count%10)*.0001),str(31.2304+(count%10)*.0001)],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
  count+=1;time.sleep(2)
 sys.exit(process.returncode)
finally:
 if process.poll() is None:process.terminate()
