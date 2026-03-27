package com.example.motoguardian.di

import com.example.motoguardian.core.network.GoogleAqiService
import com.example.motoguardian.features.weather.AirQualityRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideRetrofit(): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://airquality.googleapis.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideGoogleAqiService(retrofit: Retrofit): GoogleAqiService {
        return retrofit.create(GoogleAqiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAirQualityRepository(googleAqiService: GoogleAqiService): AirQualityRepository {
        return AirQualityRepository(googleAqiService)
    }
}