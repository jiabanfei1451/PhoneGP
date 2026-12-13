using System;
using System.Runtime.InteropServices;

namespace PhoneGP.Core
{
    /// <summary>
    /// 改 Windows 默认播放设备。用的是未公开但稳定的 IPolicyConfig（Win7 至今都能用）。
    /// 「手机当电脑音响」就是把默认输出切到虚拟声卡的 CABLE Input。
    /// </summary>
    public static class DefaultAudioDevice
    {
        [StructLayout(LayoutKind.Sequential)]
        struct PROPERTYKEY { public Guid fmtid; public int pid; }

        [StructLayout(LayoutKind.Sequential)]
        struct PROPVARIANT { public ushort vt; public ushort a; public ushort b; public ushort c; public IntPtr p; public IntPtr q; }

        [ComImport, Guid("870af99c-171d-4f9e-af0d-e63df40c2bc9")]
        class CPolicyConfigClient { }

        [ComImport, Guid("f8679f50-850a-41cf-9c72-430f290290c8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IPolicyConfig
        {
            [PreserveSig] int GetMixFormat([MarshalAs(UnmanagedType.LPWStr)] string id, IntPtr fmt);
            [PreserveSig] int GetDeviceFormat([MarshalAs(UnmanagedType.LPWStr)] string id, [MarshalAs(UnmanagedType.Bool)] bool def, IntPtr fmt);
            [PreserveSig] int ResetDeviceFormat([MarshalAs(UnmanagedType.LPWStr)] string id);
            [PreserveSig] int SetDeviceFormat([MarshalAs(UnmanagedType.LPWStr)] string id, IntPtr endpoint, IntPtr mix);
            [PreserveSig] int GetProcessingPeriod([MarshalAs(UnmanagedType.LPWStr)] string id, [MarshalAs(UnmanagedType.Bool)] bool def, IntPtr a, IntPtr b);
            [PreserveSig] int SetProcessingPeriod([MarshalAs(UnmanagedType.LPWStr)] string id, IntPtr period);
            [PreserveSig] int GetShareMode([MarshalAs(UnmanagedType.LPWStr)] string id, IntPtr mode);
            [PreserveSig] int SetShareMode([MarshalAs(UnmanagedType.LPWStr)] string id, IntPtr mode);
            [PreserveSig] int GetPropertyValue([MarshalAs(UnmanagedType.LPWStr)] string id, ref PROPERTYKEY key, out PROPVARIANT pv);
            [PreserveSig] int SetPropertyValue([MarshalAs(UnmanagedType.LPWStr)] string id, ref PROPERTYKEY key, ref PROPVARIANT pv);
            [PreserveSig] int SetDefaultEndpoint([MarshalAs(UnmanagedType.LPWStr)] string id, int role);
            [PreserveSig] int SetEndpointVisibility([MarshalAs(UnmanagedType.LPWStr)] string id, [MarshalAs(UnmanagedType.Bool)] bool visible);
        }

        /// <summary>把某个播放端点设成默认（控制台/多媒体/通信三个角色一起）。</summary>
        public static bool SetDefaultRender(string endpointId)
        {
            if (string.IsNullOrEmpty(endpointId)) return false;
            try
            {
                var pc = (IPolicyConfig)new CPolicyConfigClient();
                bool ok = false;
                for (int role = 0; role <= 2; role++)
                {
                    int hr = pc.SetDefaultEndpoint(endpointId, role);
                    if (hr == 0) ok = true;
                    else Diag.Say("  切换默认设备失败 role=" + role + " hr=0x" + hr.ToString("X8"));
                }
                return ok;
            }
            catch (Exception ex)
            {
                Diag.Say("切换默认播放设备异常: " + ex.Message);
                return false;
            }
        }

        public static string Current { get { return AudioDevices.DefaultRenderId(); } }

        /// <summary>虚拟声卡「进」的那一端（CABLE Input），用来接系统声音。</summary>
        public static AudioEndpointInfo FindVirtualRender()
        {
            AudioEndpointInfo fallback = null;
            foreach (var e in AudioDevices.List())
            {
                if (e.IsCapture || !e.IsVirtual) continue;
                string n = e.Name.ToLowerInvariant();
                if (n.Contains("16ch")) continue;          // 多声道那端跳过
                if (n.Contains("input") || n.Contains("cable in")) return e;
                if (fallback == null) fallback = e;
            }
            return fallback;
        }
    }
}
