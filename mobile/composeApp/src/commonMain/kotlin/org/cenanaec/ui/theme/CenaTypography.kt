package org.cenanaec.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.inter_regular
import org.cenanaec.ui.resources.inter_medium
import org.cenanaec.ui.resources.inter_semibold
import org.cenanaec.ui.resources.inter_bold

/**
 * Complete observed Inter style catalog; names preserve sizes and explicit line-height/tracking.
 *
 * AUTO uses TextUnit.Unspecified so font metrics control layout. Uppercase source text
 * must be supplied uppercase by the caller; TextStyle does not transform content.
 * Screen overrides (Medium 14/15) and component master styles (Bold 14/15) coexist.
 *
 * @param family Bundled Inter faces shared by Android and iOS.
 */
class CenaTypography internal constructor(family: FontFamily) {
    /** Figma S:7da49042e944462bd0e1f9dbc9b675572e7b1b99, */
    val semiBold12 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 12.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:96ff672b561179a73c70844b96a9caf2a59746b3, */
    val regular12 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 12.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:720974486648fcbcbe8d5a846b7a20edb216971e, */
    val regular11 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 11.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:5f03494213bc02f905a40fc8c3349dfbc2f99181, */
    val semiBold11 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 11.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:dbef1e67b5d5aa6e03b09796096327df91879ade, */
    val medium15p036521911621094 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 15.036521911621094.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:2114e9599355cc8a9b526b53d26153c7df5bf85a, */
    val semiBold17p086956024169922 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 17.086956024169922.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:1afe29b5da8147d81172922185397e40cff347d6, */
    val regular13 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 13.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:88cb8fc95ab439edc7f653f7a55b58e34b284602, */
    val bold13 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 13.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:c2218af283acfd7ab4739e665d4d9e9b01ab3c54, */
    val bold15 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 15.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:9d05cc0ec3834fd60c8721f7302b0c3ab57b60a5, */
    val regular14 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 14.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:df1923a01464de205b63390c70036c12a83f6889, */
    val semiBold14p182173728942871 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 14.182173728942871.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:ceb8e5869b476bed9d4a9720d5336bc36c0b9f61, */
    val semiBold15p890869140625 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 15.890869140625.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:5f41fe085daa0d7830353f85a82cab2096ea9048, */
    val regular15p378260612487793 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 15.378260612487793.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:21221e4e8858ce997e693ed708a431fa798b1f31, */
    val semiBold15p720000267028809 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 15.720000267028809.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:cd57f60feea4971372e4fc20b87543623649f769, */
    val bold25p9721736907959 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 25.9721736907959.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:c1a308a00df37b153ec64dad305f5f2ade750417, */
    val regular15p5491304397583 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 15.5491304397583.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:5dc6b9c59095661672c10002decd9a6ea70fc540, */
    val semiBold14p180000305175781 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 14.180000305175781.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:5c56ecf28022ed55243a1000b1f113f7f7407c11, */
    val bold22 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 22.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:1e93a0117f91e15af96e5806523380b8bad36b9d, */
    val regular15Line21 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.em,
    )

    /** Figma S:4c0a056da5a84f86702db6433ef1bffe03981d21, */
    val bold23 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 23.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:5288329650f39c4aa1ec2a2d39d3c52b643b8bef, */
    val regular17 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 17.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:754cd0c09c417916dab69e4dd89b55aafed6a2c2, */
    val semiBold24 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 24.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:65468ff1e0be1bca0f0ae32f00aaae35e05c182a, */
    val medium21 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 21.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:d326237c7c1bcce197b2065948b98d74facb864e, */
    val medium12 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 12.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:4e23ecb050d90bb50430bf77499e8aacc84665d4, */
    val semiBold14 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 14.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:422899d20fbd5e1702e23e46dfd5f851e6b5c344, */
    val semiBold13 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 13.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:47c4c77c613a86321ddc6c976ae4840810cd840a, */
    val regular10 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 10.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:792490c3260de216731b3f99794b714d941e270f, */
    val semiBold15 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 15.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:e9b44f4f15ba42f16e0b342214992dfcc78ac7af, */
    val medium15 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 15.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:e9d91bf46dde14e79fd56075033ec05a26aba034, */
    val bold11Tracking0p5 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 11.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.5.sp,
    )

    /** Figma S:b9f7b77d57861e2bcf7c659f9ce152da455f458d, */
    val bold28Line100 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 28.sp, lineHeight = 1.em, letterSpacing = 0.em,
    )

    /** Figma S:d24430f4f3fccfae472485b53cddc7ac379a981b, */
    val regular15 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 15.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:cb6f8dff48fd7c30b35587e2cf673a862e15f82d, */
    val semiBold16 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 16.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:965f8ff3906559ed8f3123d4956a39f17c43a881, */
    val bold26 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 26.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:cc70d847b71f29efe4fa1d974257144fc9f02744, */
    val bold16 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 16.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:b71a1555278b990ca9d5d4189ac49e7275f5c562, */
    val bold14 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 14.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:5bc4710378c5a3757d5d50daf83264e2ccfaa200, */
    val bold18 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 18.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:f4a937d874cfbf4385f713b67b3ccca716c43af7, */
    val bold11 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 11.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:3ee511bebcf5e375a318d878f07473345e8429cf, */
    val medium16 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 16.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:c57bee2da4dafd3d0201968e6ee9ec1ad878dd99, */
    val semiBold17 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(600),
        fontSize = 17.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:3ca8b1c5306efa98483374cfae07209ed9ff365c, */
    val medium13 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 13.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:001819782a82bd14b28692acef534d6b9bf48c1c, */
    val medium14 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 14.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:c87f4ed56845ad2efb9d9d3ced9d8dd7b032a029, Supply uppercase text. */
    val bold11Uppercase = TextStyle(
        fontFamily = family, fontWeight = FontWeight(700),
        fontSize = 11.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:8b7bcbeb290904d01a566167993f830a6430db5c, */
    val regular11Line17 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 11.sp, lineHeight = 17.sp, letterSpacing = 0.em,
    )

    /** Figma S:57333a8ebc5953a3d819ad80e0f16d4b87e5ad7a, */
    val regular14Line22 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.em,
    )

    /** Figma S:14b9f46523fbb392d7431768aa6407c3073199c3, */
    val regular18 = TextStyle(
        fontFamily = family, fontWeight = FontWeight(400),
        fontSize = 18.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    /** Figma S:6d8bdab662163da3b177aeb4e0b7ceddacca10ed, */
    val selectorPosition = TextStyle(
        fontFamily = family, fontWeight = FontWeight(500),
        fontSize = 15.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
    )

    val authHeading = bold22
    val signInHeading = bold25p9721736907959
    val homeGreeting = bold23
    val eventHeading = bold26
    val screenHeader = semiBold17
    val authButton = semiBold17p086956024169922
    val authInput = regular13
    val largeDate = bold28Line100
    val eventDetailsPosition = medium14
}

/**
 * Loads four bundled Inter faces through Compose resources and remembers the style catalog.
 *
 * Call inside composition. Resource loading follows the platform Compose resource lifecycle;
 * no network requests, Android resource IDs, or platform font assumptions are involved.
 *
 * @return Catalog using real 400/500/600/700 faces rather than synthesized weights.
 */
@Composable
internal fun rememberCenaTypography(): CenaTypography {
    val regular = Font(Res.font.inter_regular, FontWeight.Normal)
    val medium = Font(Res.font.inter_medium, FontWeight.Medium)
    val semibold = Font(Res.font.inter_semibold, FontWeight.SemiBold)
    val bold = Font(Res.font.inter_bold, FontWeight.Bold)
    return remember(regular, medium, semibold, bold) {
        CenaTypography(FontFamily(regular, medium, semibold, bold))
    }
}

