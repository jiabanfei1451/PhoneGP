using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;

namespace PhoneGP.Core
{
    /// <summary>一个播放/录音端点（就是系统「声音设置」里能看到的那些设备）。</summary>
    public sealed class AudioEndpointInfo
    {
        public string Id;        // {0.0.1.00000000}.{guid}
        public string Name;      // CABLE Output / 扬声器 (Realtek)
        public bool IsCapture;   // true = 录音端点
        public bool IsVirtual;   // 虚拟声卡（VB-Cable / VoiceMeeter 等）

        public string Display
        {
            get { return (IsCapture ? "录音 · " : "播放 · ") + Name; }
        }
    }

    /// <summary>用 CoreAudio 枚举端点，取友好名。用来让用户选「从哪张声卡采集」。</summary>
    public static class AudioDevices
    {
        [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
        class MMDeviceEnumeratorComObject { }

        [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDeviceEnumerator
        {
            int EnumAudioEndpoints(int dataFlow, int stateMask, out IMMDeviceCollection devices);
            int GetDefaultAudioEndpoint(int dataFlow, int role, out IntPtr device);
            int GetDevice([MarshalAs(UnmanagedType.LPWStr)] string id, out IntPtr device);
        }

        [ComImport, Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDeviceCollection
        {
            int GetCount(out int count);
            int Item(int index, out IntPtr device);
        }

        [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDevice
        {
            int Activate(ref Guid iid, int clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object iface);
            int OpenPropertyStore(int access, out IPropertyStore props);
            int GetId([MarshalAs(UnmanagedType.LPWStr)] out string id);
        }

        [ComImport, Guid("886d8eeb-8cf2-4446-8d02-cdba1dbdcf99"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IPropertyStore
        {
            int GetCount(out int count);
            int GetAt(int index, out PROPERTYKEY key);
            int GetValue(ref PROPERTYKEY key, out PROPVARIANT value);
            int SetValue(ref PROPERTYKEY key, ref PROPVARIANT value);
            int Commit();
        }

        [StructLayout(LayoutKind.Sequential)]
        struct PROPERTYKEY { public Guid fmtid; public int pid; }

        [StructLayout(LayoutKind.Sequential)]
        struct PROPVARIANT
        {
            public ushort vt; public ushort w1; public ushort w2; public ushort w3;
            public IntPtr p; public IntPtr p2;
        }

        [DllImport("ole32.dll")] static extern int CoInitializeEx(IntPtr reserved, int coInit);
        [DllImport("ole32.dll")] static extern int PropVariantClear(ref PROPVARIANT pv);

        static PROPERTYKEY PkeyName()
        {
            PROPERTYKEY k = new PROPERTYKEY();
            k.fmtid = new Guid("a45c254e-df1c-4efd-8020-67d146a850e0");   // PKEY_Device_FriendlyName
            k.pid = 14;
            return k;
        }

        public static bool IsVirtualName(string name)
        {
            if (string.IsNullOrEmpty(name)) return false;
            string s = name.ToLowerInvariant();
            return s.Contains("cable") || s.Contains("virtual") || s.Contains("voicemeeter")
                || s.Contains("vb-audio") || s.Contains("vb_audio") || s.Contains("scream")
                || s.Contains("虚拟");
        }

        /// <summary>列出所有「已启用」的端点和虚拟声卡。</summary>
        public static List<AudioEndpointInfo> List()
        {
            var list = new List<AudioEndpointInfo>();
            try { CoInitializeEx(IntPtr.Zero, 0); } catch { }

            IMMDeviceEnumerator en = null;
            try { en = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject(); }
            catch (Exception ex) { Diag.Say("枚举音频设备失败: " + ex.Message); return list; }

            for (int flow = 0; flow <= 1; flow++)   // 0 = 播放，1 = 录音
            {
                IMMDeviceCollection col;
                if (en.EnumAudioEndpoints(flow, 1, out col) != 0 || col == null) continue;
                int count;
                col.GetCount(out count);
                for (int i = 0; i < count; i++)
                {
                    IntPtr pDev;
                    if (col.Item(i, out pDev) != 0 || pDev == IntPtr.Zero) continue;
                    string id = null, name = null;
                    try
                    {
                        IMMDevice dev = (IMMDevice)Marshal.GetObjectForIUnknown(pDev);
                        dev.GetId(out id);
                        IPropertyStore ps;
                        if (dev.OpenPropertyStore(0, out ps) == 0 && ps != null)
                        {
                            PROPERTYKEY k = PkeyName();
                            PROPVARIANT pv;
                            if (ps.GetValue(ref k, out pv) == 0)
                            {
                                if (pv.vt == 31 && pv.p != IntPtr.Zero) name = Marshal.PtrToStringUni(pv.p);
                                PropVariantClear(ref pv);
                            }
                        }
                    }
                    catch { }
                    finally { Marshal.Release(pDev); }

                    if (name == null) name = "(未命名设备)";
                    list.Add(new AudioEndpointInfo
                    {
                        Id = id,
                        Name = name,
                        IsCapture = flow == 1,
                        IsVirtual = IsVirtualName(name),
                    });
                }
            }
            return list;
        }

        public static AudioEndpointInfo FindVirtualCapture()
        {
            foreach (var e in List())
                if (e.IsCapture && e.IsVirtual) return e;
            return null;
        }

        /// <summary>系统当前默认播放端点的 id（"声音从哪出"就是它）。</summary>
        public static string DefaultRenderId()
        {
            try
            {
                CoInitializeEx(IntPtr.Zero, 0);
                var en = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
                IntPtr p;
                if (en.GetDefaultAudioEndpoint(0, 0, out p) != 0 || p == IntPtr.Zero) return null;
                try
                {
                    var dev = (IMMDevice)Marshal.GetObjectForIUnknown(p);
                    string id; dev.GetId(out id); return id;
                }
                finally { Marshal.Release(p); }
            }
            catch { return null; }
        }
    }
}
