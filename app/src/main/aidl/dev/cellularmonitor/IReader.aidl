package dev.cellularmonitor;
import android.os.ParcelFileDescriptor;
interface IReader {
    ParcelFileDescriptor open(String session, boolean dci);
    void stop(String session);
}
