// Stub mínimo de NUnit para compilar y ejecutar las pruebas fuera de Unity.
using System;

namespace NUnit.Framework
{
    [AttributeUsage(AttributeTargets.Class)] public class TestFixtureAttribute : Attribute { }
    [AttributeUsage(AttributeTargets.Method)] public class TestAttribute : Attribute { }

    public class AssertionException : Exception { public AssertionException(string m) : base(m) { } }

    public static class Assert
    {
        public static void AreEqual(object expected, object actual)
        {
            if (!Equals(expected, actual))
                throw new AssertionException("Esperado " + expected + " pero fue " + actual);
        }

        public static void AreEqual(double expected, double actual, double delta)
        {
            if (Math.Abs(expected - actual) > delta)
                throw new AssertionException("Esperado " + expected + " pero fue " + actual);
        }

        public static void IsTrue(bool condition)
        {
            if (!condition) throw new AssertionException("Se esperaba true");
        }

        public static void IsFalse(bool condition)
        {
            if (condition) throw new AssertionException("Se esperaba false");
        }

        public static T Throws<T>(Action code) where T : Exception
        {
            try { code(); }
            catch (T e) { return e; }
            throw new AssertionException("Se esperaba " + typeof(T).Name + " y no se lanzó");
        }
    }
}
