using System;
using System.Net;
using System.Net.Sockets;
using System.Threading;

namespace PhoneGP.Core
{
    internal static class NetUtil
    {
        /// <summary>
        /// 绑定并开始监听。带 SO_REUSEADDR + 重试：
        /// 引擎刚被杀掉就重启时，旧连接还停在 TIME_WAIT，直接 new TcpListener(...).Start()
        /// 会报「通常每个套接字地址只允许使用一次」→ 端口根本没监听 → 手机连不上、画面 0fps。
        /// </summary>
        public static TcpListener Listen(IPAddress addr, int port, int backlog = 16, int tries = 25)
        {
            Exception last = null;
            for (int i = 0; i < tries; i++)
            {
                TcpListener l = null;
                try
                {
                    l = new TcpListener(addr, port);
                    l.Server.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.ReuseAddress, true);
                    l.Start(backlog);
                    if (i > 0) Diag.Say("端口 " + port + " 第 " + (i + 1) + " 次重试成功");
                    return l;
                }
                catch (Exception ex)
                {
                    last = ex;
                    try { if (l != null) l.Stop(); } catch { }
                    Thread.Sleep(120);
                }
            }
            throw last ?? new Exception("bind " + port + " failed");
        }
    }
}
