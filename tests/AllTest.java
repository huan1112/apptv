package vn.vela.tv;
import org.junit.Test;

/** Runs every check in this folder under Gradle, so a release is only built when they pass. */
public class AllTest{
 @Test public void hay(){HayTest.main(new String[0]);}
 private static final String[] NONE={};
 @Test public void channels()throws Exception{ChannelTest.main(NONE);}
 @Test public void groups()throws Exception{GroupTest.main(NONE);}
 @Test public void history()throws Exception{HistoryTest.main(NONE);}
 @Test public void nativeCore()throws Exception{NativeTest.main(NONE);}
 @Test public void episodesAndPairing()throws Exception{NewTest.main(NONE);}
 @Test public void releases()throws Exception{ReleaseTest.main(NONE);}
 @Test public void seeking()throws Exception{SeekTest.main(NONE);}
 @Test public void signalLabels()throws Exception{SignalTest.main(NONE);}
 @Test public void tuning()throws Exception{TuningTest.main(NONE);}
 @Test public void recovery()throws Exception{RecoveryTest.main(NONE);}
 @Test public void accountFilms()throws Exception{CloudRefTest.main(NONE);}
 @Test public void cursor()throws Exception{SteerTest.main(NONE);}
 @Test public void driveConfirmation()throws Exception{DriveLinkTest.main(NONE);}
 @Test public void backup()throws Exception{BackupTest.main(NONE);}
 @Test public void errorLog()throws Exception{ErrorLogTest.main(NONE);}
 @Test public void homeRow()throws Exception{HomeRowTest.main(NONE);}
}
