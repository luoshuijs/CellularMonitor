package dev.cellularmonitor;
interface IReaderSession {
    int exitCode();
    oneway void stop();
}
