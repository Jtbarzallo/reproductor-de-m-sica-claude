using System;

namespace RitmoJat
{
    /// Canal de eventos: puntaje, HUD y efectos escuchan sin acoplarse al carril.
    public static class GameEvents
    {
        public static Action<NoteData, Judgement> NoteJudged;
    }
}
