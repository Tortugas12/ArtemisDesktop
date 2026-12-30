package dev.tortugas.artemis.desktop.bridge

import org.xmlpull.v1.XmlPullParserException
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Plain wording for a failed request. Exception text can hold the request address and device ID, so it is never shown. */
internal fun describeHostFailure(ex: Throwable): String = when (ex) {
    is FileNotFoundException -> "the PC does not offer this. Check that Vibepollo/Apollo is up to date"
    is SocketTimeoutException -> "the PC did not answer in time"
    is UnknownHostException -> "that name could not be found on the network"
    is ConnectException, is NoRouteToHostException -> "the PC could not be reached"
    is SSLException -> "the secure connection failed. You may need to pair again"
    is XmlPullParserException -> "the PC sent a reply that could not be read"
    else -> "the connection was interrupted"
}
