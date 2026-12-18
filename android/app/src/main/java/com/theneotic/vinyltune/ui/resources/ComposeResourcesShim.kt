package org.jetbrains.compose.resources

import androidx.annotation.ArrayRes
import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.fontResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource as androidStringArrayResource
import androidx.compose.ui.res.stringResource as androidStringResource
import androidx.compose.ui.text.font.Font as ComposeFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

@JvmInline
value class StringResource(@StringRes val id: Int)

@JvmInline
value class StringArrayResource(@ArrayRes val id: Int)

@JvmInline
value class FontResource(@FontRes val id: Int)

@JvmInline
value class DrawableResource(val id: Int)

@Composable
fun stringResource(resource: StringResource): String =
    androidStringResource(resource.id)

@Composable
fun stringResource(resource: StringResource, vararg formatArgs: Any): String =
    androidStringResource(resource.id, *formatArgs)

@Composable
fun stringArrayResource(resource: StringArrayResource): List<String> =
    androidStringArrayResource(resource.id).toList()

@Composable
fun Font(
    resource: FontResource,
    weight: FontWeight = FontWeight.Normal,
): androidx.compose.ui.text.font.Font = ComposeFont(resId = resource.id, weight = weight)

@Composable
fun painterResource(resource: DrawableResource) =
    androidx.compose.ui.res.painterResource(id = resource.id)
