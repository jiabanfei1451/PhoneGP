using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text;

namespace PhoneGP.Core
{
    /// <summary>探测本机显卡：核显是否存在、驱动是否装了。用于决定「核显兜底」能不能开。</summary>
    internal static class HardwareProbe
    {
        [DllImport("dxgi.dll")]
        static extern int CreateDXGIFactory1(ref Guid riid, out IntPtr factory);

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
        struct DXGI_ADAPTER_DESC1
        {
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string Description;
            public uint VendorId;
            public uint DeviceId;
            public uint SubSysId;
            public uint Revision;
            public UIntPtr DedicatedVideoMemory;
            public UIntPtr DedicatedSystemMemory;
            public UIntPtr SharedSystemMemory;
            public long AdapterLuid;
            public uint Flags;
        }

        public sealed class AdapterInfo
        {
            public string Name;
            public uint VendorId;
            public ulong DedicatedMemory;
            public bool IsIntel { get { return VendorId == 0x8086; } }
            public bool IsAmd { get { return VendorId == 0x1002; } }
            public bool IsSoftware { get { return VendorId == 0x1414; } }   // Microsoft Basic Render
        }

        static List<AdapterInfo> _adapters;

        /// <summary>枚举 DXGI 适配器（含核显）。失败返回空表。</summary>
        public static List<AdapterInfo> Adapters
        {
            get
            {
                if (_adapters != null) return _adapters;
                _adapters = new List<AdapterInfo>();
                try
                {
                    Guid iid = new Guid("770aae78-f26f-4dba-a829-253c83d1b387"); // IDXGIFactory1
                    IntPtr fac;
                    if (CreateDXGIFactory1(ref iid, out fac) != 0 || fac == IntPtr.Zero) return _adapters;
                    // vtable: 0=QI 1=AddRef 2=Release 3=SetPrivateData ... 12=EnumAdapters1
                    IntPtr vt = Marshal.ReadIntPtr(fac);
                    IntPtr enumFn = Marshal.ReadIntPtr(vt, 12 * IntPtr.Size);
                    var enumAdapters1 = (EnumAdapters1Fn)Marshal.GetDelegateForFunctionPointer(enumFn, typeof(EnumAdapters1Fn));

                    for (uint i = 0; ; i++)
                    {
                        IntPtr ad;
                        int hr = enumAdapters1(fac, i, out ad);
                        if (hr != 0 || ad == IntPtr.Zero) break;
                        try
                        {
                            // IDXGIAdapter1 vtable: ... 11 = GetDesc1
                            IntPtr avt = Marshal.ReadIntPtr(ad);
                            IntPtr descFn = Marshal.ReadIntPtr(avt, 8 * IntPtr.Size);   // IDXGIAdapter::GetDesc
                            var getDesc1 = (GetDesc1Fn)Marshal.GetDelegateForFunctionPointer(descFn, typeof(GetDesc1Fn));
                            DXGI_ADAPTER_DESC1 d;
                            if (getDesc1(ad, out d) == 0)
                            {
                                _adapters.Add(new AdapterInfo
                                {
                                    Name = d.Description ?? "",
                                    VendorId = d.VendorId,
                                    DedicatedMemory = (ulong)d.DedicatedVideoMemory
                                });
                            }
                        }
                        finally { Marshal.Release(ad); }
                    }
                    Marshal.Release(fac);
                }
                catch { }
                return _adapters;
            }
        }

        [UnmanagedFunctionPointer(CallingConvention.StdCall)]
        delegate int EnumAdapters1Fn(IntPtr self, uint index, out IntPtr adapter);

        [UnmanagedFunctionPointer(CallingConvention.StdCall)]
        delegate int GetDesc1Fn(IntPtr self, out DXGI_ADAPTER_DESC1 desc);

        /// <summary>找到的 Intel 核显（没有返回 null）。</summary>
        public static AdapterInfo IntelIgpu
        {
            get
            {
                foreach (var a in Adapters)
                    if (a.IsIntel && !a.IsSoftware) return a;
                return null;
            }
        }

        /// <summary>核显是否可用（有硬件 + 不是基本显示适配器）。</summary>
        public static bool IgpuReady { get { return IntelIgpu != null; } }

        public static string Summary()
        {
            var sb = new StringBuilder();
            foreach (var a in Adapters)
                sb.Append(a.Name + (a.IsIntel ? "（Intel 核显）" : a.IsAmd ? "（独显）" : "") + "；");
            return sb.Length == 0 ? "未枚举到显卡" : sb.ToString().TrimEnd('；');
        }
    }
}
