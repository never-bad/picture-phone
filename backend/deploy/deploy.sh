#!/usr/bin/env bash
# 亲情视频电话服务端一键部署（Ubuntu 22.04/24.04，在云服务器上执行）
# 用法：
#   1. 本机执行  scp -r backend/* root@<服务器IP>:/opt/vtel/backend/
#      （建议把本机 backend/data/vtel.db 与 data/media/ 一起拷过去，联系人/照片无缝迁移）
#   2. 服务器上执行  bash /opt/vtel/backend/deploy/deploy.sh
set -e
APP_DIR=${APP_DIR:-/opt/vtel/backend}
cd "$APP_DIR"

echo "[1/4] 安装 Python venv 与依赖"
apt-get update -qq && apt-get install -y -qq python3-venv >/dev/null
[ -d .venv ] || python3 -m venv .venv
.venv/bin/pip install -q -r requirements.txt

echo "[2/4] 安装 systemd 服务（开机自启 + 崩溃 5s 自动拉起）"
sed -e "s|__APP_DIR__|$APP_DIR|" deploy/vtel.service.template > /etc/systemd/system/vtel.service
systemctl daemon-reload
systemctl enable --now vtel

echo "[3/4] 放行防火墙端口 8000（云控制台的安全组也要放行）"
ufw allow 8000/tcp 2>/dev/null || true

echo "[4/4] 验证"
sleep 2
systemctl --no-pager status vtel | head -8
echo
echo "完成！验证地址： http://<服务器IP>:8000/admin/"
echo "平板端：SetupActivity 里把服务端地址改为 http://<服务器IP>:8000"
