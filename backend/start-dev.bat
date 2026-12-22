@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ============================================
echo  亲情视频电话 服务端启动（联调用）
echo  管理端: http://192.168.1.6:8000/admin/index.html  口令 123456
echo  保持本窗口开启即可；停止请关窗口或按 Ctrl+C
echo ============================================
"D:\Anaconda\anaconda\python.exe" -m uvicorn src.main:app --host 0.0.0.0 --port 8000
pause
