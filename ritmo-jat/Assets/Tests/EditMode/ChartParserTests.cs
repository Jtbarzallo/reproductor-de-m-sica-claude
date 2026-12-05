using System.IO;
using NUnit.Framework;
using RitmoJat;

[TestFixture]
public class ChartParserTests
{
    private const string Basic =
        "[Song]\n{\n  Name = \"Demo\"\n  Resolution = 192\n  Offset = 0\n}\n" +
        "[SyncTrack]\n{\n  0 = B 120000\n}\n" +
        "[ExpertSingle]\n{\n  192 = N 0 0\n  384 = N 2 192\n  576 = N 7 0\n  768 = N 4 0\n}\n";

    [Test]
    public void ReadsTitleAndBpm()
    {
        ChartData c = ChartParser.Parse(Basic);
        Assert.AreEqual("Demo", c.title);
        Assert.AreEqual(120.0, c.bpm, 0.001);
    }

    [Test]
    public void ConvertsTicksToSecondsAtConstantTempo()
    {
        ChartData c = ChartParser.Parse(Basic);
        // 192 ticks a 120 BPM con resolución 192 = 0.5 s
        Assert.AreEqual(3, c.notes.Length);          // la lane 7 se ignora
        Assert.AreEqual(0.5, c.notes[0].time, 0.0001);
        Assert.AreEqual(1.0, c.notes[1].time, 0.0001);
        Assert.AreEqual(2.0, c.notes[2].time, 0.0001);   // tick 768 = 2.0 s (la nota de lane 7 en 576 se ignoró)
    }

    [Test]
    public void HoldLengthIsInSeconds()
    {
        const string hold = "[Song]\n{\n  Resolution = 192\n}\n[SyncTrack]\n{\n  0 = B 120000\n}\n" +
                            "[ExpertSingle]\n{\n  192 = N 1 192\n}\n";
        ChartData c = ChartParser.Parse(hold);
        Assert.AreEqual(0.5, c.notes[0].duration, 0.0001);
    }

    [Test]
    public void TempoChangeIsApplied()
    {
        const string tempo = "[Song]\n{\n  Resolution = 192\n}\n[SyncTrack]\n{\n  0 = B 120000\n  384 = B 60000\n}\n" +
                             "[ExpertSingle]\n{\n  576 = N 0 0\n}\n";
        ChartData c = ChartParser.Parse(tempo);
        // 384 ticks a 120 BPM = 1.0 s; luego 192 ticks a 60 BPM = 1.0 s; total 2.0 s
        Assert.AreEqual(2.0, c.notes[0].time, 0.0001);
    }

    [Test]
    public void OffsetIsAddedToEveryNote()
    {
        const string offset = "[Song]\n{\n  Resolution = 192\n  Offset = 0.25\n}\n[SyncTrack]\n{\n  0 = B 120000\n}\n" +
                              "[ExpertSingle]\n{\n  192 = N 0 0\n}\n";
        ChartData c = ChartParser.Parse(offset);
        Assert.AreEqual(0.75, c.notes[0].time, 0.0001);
    }

    [Test]
    public void NotesComeOutSorted()
    {
        const string unsorted = "[Song]\n{\n  Resolution = 192\n}\n[SyncTrack]\n{\n  0 = B 120000\n}\n" +
                                "[ExpertSingle]\n{\n  768 = N 0 0\n  192 = N 1 0\n}\n";
        ChartData c = ChartParser.Parse(unsorted);
        Assert.IsTrue(c.notes[0].time < c.notes[1].time);
    }

    [Test]
    public void MissingTempoDefaultsTo120()
    {
        const string noSync = "[Song]\n{\n  Resolution = 192\n}\n[ExpertSingle]\n{\n  192 = N 0 0\n}\n";
        ChartData c = ChartParser.Parse(noSync);
        Assert.AreEqual(0.5, c.notes[0].time, 0.0001);
    }

    [Test]
    public void ThrowsWhenThereIsNoGuitarTrack()
    {
        Assert.Throws<InvalidDataException>(() => ChartParser.Parse("[Song]\n{\n  Resolution = 192\n}\n"));
    }
}
