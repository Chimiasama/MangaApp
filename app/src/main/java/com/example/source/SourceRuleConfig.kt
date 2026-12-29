package com.example.source

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SourceRuleConfig(
    @param:Json(name = "id") val id: String,
    @param:Json(name = "name") val name: String,
    @param:Json(name = "baseUrl") val baseUrl: String,
    @param:Json(name = "isNsfw") val isNsfw: Boolean = false,
    @param:Json(name = "lang") val lang: String = "pt-BR",
    
    // Selectors for listing/search
    @param:Json(name = "listSelector") val listSelector: String,
    @param:Json(name = "titleSelector") val titleSelector: String,
    @param:Json(name = "coverAttrSelector") val coverAttrSelector: String,
    @param:Json(name = "linkAttrSelector") val linkAttrSelector: String,
    
    // Selectors for details
    @param:Json(name = "detailDescSelector") val detailDescSelector: String = "",
    @param:Json(name = "detailAuthorSelector") val detailAuthorSelector: String = "",
    
    // Selectors for chapters
    @param:Json(name = "chapterListSelector") val chapterListSelector: String,
    @param:Json(name = "chapterTitleSelector") val chapterTitleSelector: String,
    @param:Json(name = "chapterLinkSelector") val chapterLinkSelector: String,
    
    // Selectors for chapter reader pages
    @param:Json(name = "pageImageSelector") val pageImageSelector: String,
    @param:Json(name = "pageImageAttr") val pageImageAttr: String = "src"
)
