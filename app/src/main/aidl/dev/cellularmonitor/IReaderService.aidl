package dev.cellularmonitor;
import android.os.ParcelFileDescriptor;
import dev.cellularmonitor.IReaderSession;
interface IReaderService {
    IReaderSession open(boolean dci, in ParcelFileDescriptor output);
}
