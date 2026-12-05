// Stub mínimo de UnityEngine: solo para compilar los scripts fuera de Unity (verificación de sintaxis y tipos).
using System;
using System.Collections.Generic;

namespace UnityEngine
{
    public class SerializeFieldAttribute : Attribute { }
    public class TooltipAttribute : Attribute { public TooltipAttribute(string t) { } }
    public class RequireComponentAttribute : Attribute { public RequireComponentAttribute(Type t) { } }

    public class Object
    {
        public static T Instantiate<T>(T original) where T : Object { return default(T); }
        public static void Destroy(Object o) { }
    }

    public struct Vector3
    {
        public float x, y, z;
        public Vector3(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
        public static Vector3 up { get { return new Vector3(0, 1, 0); } }
    }

    public class GameObject : Object
    {
        public void SetActive(bool v) { }
        public bool activeSelf { get { return true; } }
    }

    public class Component : Object
    {
        public Transform transform { get; set; }
        public GameObject gameObject { get; set; }
        public T GetComponent<T>() where T : Component { return null; }
    }

    public class Transform : Component
    {
        public Vector3 position { get; set; }
        public Vector3 localScale { get; set; }
    }

    public class Behaviour : Component { public bool enabled { get; set; } }

    public class MonoBehaviour : Behaviour
    {
        private void Awake() { }
        private void Start() { }
        private void Update() { }
        private void OnEnable() { }
        private void OnDisable() { }
        private void OnDestroy() { }
    }

    public class AudioClip : Object { }
    public class TextAsset : Object { public string text { get; set; } }

    public class AudioSource : Component
    {
        public AudioClip clip { get; set; }
        public void PlayScheduled(double t) { }
        public void Play() { }
        public void Stop() { }
    }

    public static class AudioSettings
    {
        public static double dspTime { get { return 0; } }
    }

    public enum KeyCode { None, A, D, F, J, K, L, Space }

    public static class Input
    {
        public static bool GetKeyDown(KeyCode k) { return false; }
        public static bool GetKeyUp(KeyCode k) { return false; }
    }

    public static class Mathf
    {
        public static int RoundToInt(float f) { return (int)Math.Round(f); }
    }

    public static class Debug
    {
        public static void Log(object o) { }
    }

    public static class JsonUtility
    {
        public static T FromJson<T>(string json) { return default(T); }
        public static string ToJson(object o, bool pretty) { return ""; }
    }
}

namespace UnityEngine.Pool
{
    public class ObjectPool<T> where T : class
    {
        public ObjectPool(Func<T> createFunc, Action<T> actionOnGet, Action<T> actionOnRelease,
                          Action<T> actionOnDestroy, bool collectionCheck, int defaultCapacity, int maxSize) { }
        public T Get() { return null; }
        public void Release(T item) { }
    }
}
