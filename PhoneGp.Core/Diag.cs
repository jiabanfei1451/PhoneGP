using System;

namespace PhoneGP.Core
{
    public static class Diag
    {
        public static event Action<string> Logged;

        public static void Say(string s)
        {
            try { Console.Out.WriteLine(s); } catch { }
            var h = Logged;
            if (h != null) { try { h(s); } catch { } }
        }
    }
}
