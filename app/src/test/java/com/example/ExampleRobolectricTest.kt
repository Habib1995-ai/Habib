package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ProblemSolution
import com.example.data.model.Scene3DJsonCodec
import com.example.util.ImagePreprocessor
import com.example.util.Scene3DSynthesizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("انیشتین همراته", appName)
  }

  @Test
  fun `scene3d json codec roundtrips cleanly`() {
    val sol = ProblemSolution(
      subject = "شیمی",
      topic = "حلقه بنزن",
      identifiedProblem = "ساختار بنزن را رسم کنید",
      finalAnswer = "شش‌ضلعی مسطح با زاویه ۱۲۰ درجه"
    )
    val scene = Scene3DSynthesizer.resolveScene(sol)
    val json = Scene3DJsonCodec.toJsonString(scene)
    val decoded = Scene3DJsonCodec.fromJsonString(json)

    assertNotNull(decoded)
    assertEquals(scene.sceneType, decoded!!.sceneType)
    assertEquals(scene.shapeVariant, decoded.shapeVariant)
    assertEquals(scene.nodes.size, decoded.nodes.size)
    assertEquals(scene.edges.size, decoded.edges.size)
  }

  @Test
  fun `image preprocessor crops to viewfinder and enhances ocr`() {
    val source = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    source.eraseColor(Color.rgb(220, 220, 220))

    val cropped = ImagePreprocessor.cropToViewfinder(
      bitmap = source,
      viewWidth = 1080f,
      viewHeight = 1920f,
      frameLeft = 65f,
      frameTop = 450f,
      frameWidth = 950f,
      frameHeight = 920f
    )

    assertTrue(cropped.width in 900..1080)
    assertTrue(cropped.height in 880..1100)

    val enhanced = ImagePreprocessor.enhanceForOcr(cropped)
    assertEquals(cropped.width, enhanced.width)
    assertEquals(cropped.height, enhanced.height)
  }
}
