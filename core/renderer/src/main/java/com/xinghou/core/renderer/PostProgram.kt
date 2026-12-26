package com.xinghou.core.renderer

import android.opengl.GLES20
import android.opengl.GLES30

/**
 * C5 后期渲染器：场景先渲染到离屏 FBO（含粒子），HIGH 走半分辨率亮度提取 + 两趟高斯模糊，
 * 再与场景合成并应用 ACES + dither 输出到默认帧缓冲；MEDIUM 跳过 bloom 仅合成；FBO 尺寸随表面变化重建。
 */
internal class PostProgram {
    private var vao = 0
    private var brightProgram = 0
    private var blurProgram = 0
    private var compositeProgram = 0
    private var sceneFbo = 0
    private var sceneTex = 0
    private var bloomFboA = 0
    private var bloomTexA = 0
    private var bloomFboB = 0
    private var bloomTexB = 0
    private var width = 0
    private var height = 0
    private var bloomWidth = 0
    private var bloomHeight = 0
    private var failed = false

    private var uBrightScene = -1
    private var uBrightTexel = -1
    private var uBrightThreshold = -1
    private var uBlurTexture = -1
    private var uBlurDirection = -1
    private var uCompositeScene = -1
    private var uCompositeBloom = -1
    private var uCompositeBloomStrength = -1
    private var uCompositeExposure = -1
    private var uCompositeDither = -1

    fun create() {
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
        brightProgram = link(PostShaders.VERTEX, PostShaders.BRIGHT)
        blurProgram = link(PostShaders.VERTEX, PostShaders.BLUR)
        compositeProgram = link(PostShaders.VERTEX, PostShaders.COMPOSITE)
        uBrightScene = GLES20.glGetUniformLocation(brightProgram, "uScene")
        uBrightTexel = GLES20.glGetUniformLocation(brightProgram, "uTexel")
        uBrightThreshold = GLES20.glGetUniformLocation(brightProgram, "uThreshold")
        uBlurTexture = GLES20.glGetUniformLocation(blurProgram, "uTexture")
        uBlurDirection = GLES20.glGetUniformLocation(blurProgram, "uDirection")
        uCompositeScene = GLES20.glGetUniformLocation(compositeProgram, "uScene")
        uCompositeBloom = GLES20.glGetUniformLocation(compositeProgram, "uBloom")
        uCompositeBloomStrength = GLES20.glGetUniformLocation(compositeProgram, "uBloomStrength")
        uCompositeExposure = GLES20.glGetUniformLocation(compositeProgram, "uExposure")
        uCompositeDither = GLES20.glGetUniformLocation(compositeProgram, "uDither")
    }

    /** 绑定离屏场景 FBO；尺寸变化时重建目标，失败返回 false 由调用方回退直出渲染。 */
    fun beginScene(w: Int, h: Int): Boolean {
        if (w <= 0 || h <= 0 || failed) return false
        if (!ensureSize(w, h)) return false
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)
        GLES20.glViewport(0, 0, w, h)
        return true
    }

    /** 场景与粒子绘制完毕后：可选 bloom → ACES + dither 合成到默认帧缓冲。 */
    fun endSceneAndPresent(w: Int, h: Int, params: PostParams) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        val useBloom = params.bloomStrength > 0f && bloomFboA != 0 && bloomFboB != 0
        if (useBloom) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
            GLES20.glViewport(0, 0, bloomWidth, bloomHeight)
            GLES20.glUseProgram(brightProgram)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex)
            if (uBrightScene >= 0) GLES20.glUniform1i(uBrightScene, 0)
            if (uBrightTexel >= 0) GLES20.glUniform2f(uBrightTexel, 1f / w, 1f / h)
            if (uBrightThreshold >= 0) GLES20.glUniform1f(uBrightThreshold, params.bloomThreshold)
            drawFullscreen()
            blurPass(bloomTexA, bloomFboB, params.bloomRadius / bloomWidth, 0f)
            blurPass(bloomTexB, bloomFboA, 0f, params.bloomRadius / bloomHeight)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(compositeProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex)
        if (uCompositeScene >= 0) GLES20.glUniform1i(uCompositeScene, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (useBloom) bloomTexA else sceneTex)
        if (uCompositeBloom >= 0) GLES20.glUniform1i(uCompositeBloom, 1)
        if (uCompositeBloomStrength >= 0) {
            GLES20.glUniform1f(uCompositeBloomStrength, if (useBloom) params.bloomStrength else 0f)
        }
        if (uCompositeExposure >= 0) GLES20.glUniform1f(uCompositeExposure, params.exposure)
        if (uCompositeDither >= 0) GLES20.glUniform1f(uCompositeDither, if (params.dither) 1f else 0f)
        drawFullscreen()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glUseProgram(0)
    }

    private fun blurPass(sourceTex: Int, targetFbo: Int, dx: Float, dy: Float) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, targetFbo)
        GLES20.glViewport(0, 0, bloomWidth, bloomHeight)
        GLES20.glUseProgram(blurProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTex)
        if (uBlurTexture >= 0) GLES20.glUniform1i(uBlurTexture, 0)
        if (uBlurDirection >= 0) GLES20.glUniform2f(uBlurDirection, dx, dy)
        drawFullscreen()
    }

    private fun drawFullscreen() {
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
    }

    private fun ensureSize(w: Int, h: Int): Boolean {
        if (w == width && h == height && sceneFbo != 0) return true
        return try {
            releaseTargets()
            width = w
            height = h
            bloomWidth = maxOf(w / 2, 1)
            bloomHeight = maxOf(h / 2, 1)
            sceneTex = createTexture(w, h)
            sceneFbo = createFbo(sceneTex)
            bloomTexA = createTexture(bloomWidth, bloomHeight)
            bloomFboA = createFbo(bloomTexA)
            bloomTexB = createTexture(bloomWidth, bloomHeight)
            bloomFboB = createFbo(bloomTexB)
            true
        } catch (t: Throwable) {
            releaseTargets()
            width = 0
            height = 0
            // 目标创建失败后不再逐帧重试，由调用方回退直出渲染并记录一次诊断
            failed = true
            false
        }
    }

    private fun createTexture(w: Int, h: Int): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texture = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return texture
    }

    private fun createFbo(texture: Int): Int {
        val framebuffers = IntArray(1)
        GLES20.glGenFramebuffers(1, framebuffers, 0)
        val fbo = framebuffers[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texture, 0)
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            throw GlesInitException("post framebuffer incomplete: $status")
        }
        return fbo
    }

    private fun releaseTargets() {
        if (sceneFbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)
            sceneFbo = 0
        }
        if (bloomFboA != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(bloomFboA), 0)
            bloomFboA = 0
        }
        if (bloomFboB != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(bloomFboB), 0)
            bloomFboB = 0
        }
        if (sceneTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(sceneTex), 0)
            sceneTex = 0
        }
        if (bloomTexA != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(bloomTexA), 0)
            bloomTexA = 0
        }
        if (bloomTexB != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(bloomTexB), 0)
            bloomTexB = 0
        }
    }

    private fun link(vertexSource: String, fragmentSource: String): Int {
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        if (program == 0) {
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            throw GlesInitException("post program creation failed")
        }
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw GlesInitException("post program link failed: $log")
        }
        return program
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) throw GlesInitException("post glCreateShader failed type=$type")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw GlesInitException("post shader compile failed type=$type: $log")
        }
        return shader
    }

    fun release() {
        releaseTargets()
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            vao = 0
        }
        if (brightProgram != 0) {
            GLES20.glDeleteProgram(brightProgram)
            brightProgram = 0
        }
        if (blurProgram != 0) {
            GLES20.glDeleteProgram(blurProgram)
            blurProgram = 0
        }
        if (compositeProgram != 0) {
            GLES20.glDeleteProgram(compositeProgram)
            compositeProgram = 0
        }
    }
}
