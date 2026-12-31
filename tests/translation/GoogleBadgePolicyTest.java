package ru.govorun.keyboard.ui;
public class GoogleBadgePolicyTest {
 public static void main(String[] args){
  int count=0;
  for(String mode:new String[]{"auto","white","grey","invalid",null})
   for(int w=10;w<=210;w++)for(int g=10;g<=210;g++){
    double wc=w/10.0,gc=g/10.0;
    boolean expected="white".equals(mode)&&wc>=4.5?true:
     "grey".equals(mode)&&gc>=4.5?false:wc>=gc;
    if(GoogleBadgePolicy.useWhite(mode,wc,gc)!=expected)throw new AssertionError();
    count++;
   }
  System.out.println(count+" badge preference and readability cases PASS");
 }
}
