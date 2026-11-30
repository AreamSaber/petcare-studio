import type { GlobalThemeOverrides } from 'naive-ui'

export const petCareThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#2A9D8F',
    primaryColorHover: '#21867A',
    primaryColorPressed: '#1A6E64',
    primaryColorSuppl: '#38B2A3',
    infoColor: '#3B82F6',
    successColor: '#10B981',
    warningColor: '#F59E0B',
    errorColor: '#E76F51',
    bodyColor: '#FAF9F6',
    cardColor: '#FFFFFF',
    borderColor: '#EFECE6',
    textColorBase: '#1F2937',
    textColor2: '#4B5563',
    textColor3: '#9CA3AF',
    borderRadius: '12px',
    borderRadiusSmall: '8px',
    fontFamily: 'Inter, "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif'
  },
  Card: {
    borderRadius: '16px',
    borderColor: '#EFECE6',
    paddingMedium: '20px 24px'
  },
  Button: {
    borderRadiusMedium: '10px',
    fontWeightStrong: '600'
  },
  Tag: {
    borderRadius: '9999px'
  }
}
