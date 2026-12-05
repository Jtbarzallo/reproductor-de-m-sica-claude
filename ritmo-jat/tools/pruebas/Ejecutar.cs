// Ejecutor mínimo: corre las pruebas marcadas con [TestFixture] y [Test].
using System;
using System.Reflection;
using NUnit.Framework;

public static class Ejecutor
{
    public static int Main()
    {
        int ok = 0, fallos = 0;
        foreach (Type t in Assembly.GetExecutingAssembly().GetTypes())
        {
            if (t.GetCustomAttributes(typeof(TestFixtureAttribute), false).Length == 0) continue;
            foreach (MethodInfo m in t.GetMethods(BindingFlags.Public | BindingFlags.Instance))
            {
                if (m.GetCustomAttributes(typeof(TestAttribute), false).Length == 0) continue;
                try
                {
                    m.Invoke(Activator.CreateInstance(t), null);
                    ok++;
                    Console.WriteLine("OK     " + t.Name + "." + m.Name);
                }
                catch (Exception e)
                {
                    fallos++;
                    Exception inner = e.InnerException ?? e;
                    Console.WriteLine("FALLA  " + t.Name + "." + m.Name + " -> " + inner.Message);
                }
            }
        }
        Console.WriteLine("\n" + ok + " pasaron, " + fallos + " fallaron.");
        return fallos == 0 ? 0 : 1;
    }
}
