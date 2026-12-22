@echo off
rem 一键启动亲情视频电话服务端：双击本文件即可，浏览器访问 http://localhost:8000/admin/
rem 如 Python 路径不同，请修改下面一行
cd /d %~dp0
D:\miniconda\python.exe -m uvicorn src.main:app --host 0.0.0.0 --port 8000
pause
