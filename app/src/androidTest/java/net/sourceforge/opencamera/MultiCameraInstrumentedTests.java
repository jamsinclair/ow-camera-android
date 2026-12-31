package net.sourceforge.opencamera;

import org.junit.experimental.categories.Categories;
import org.junit.runner.RunWith;
import org.junit.runners.Suite;

/** Tests to run specifically on devices where MainActivity.isMultiCamEnabled() returns true.
 */

@RunWith(Categories.class)
@Categories.IncludeCategory(MultiCameraTests.class)
@Suite.SuiteClasses({InstrumentedTest.class})
public class MultiCameraInstrumentedTests {}
