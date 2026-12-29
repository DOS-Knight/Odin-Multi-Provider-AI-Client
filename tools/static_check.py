#!/usr/bin/env python3
"""Heuristic Kotlin/Compose checker (NOT a compiler). Nested-comment aware.
Checks: unclosed block comments, missing common Compose imports, composable calls in non-@Composable funs, bad imports."""
import re,sys,glob,os
root=sys.argv[1] if len(sys.argv)>1 else 'app/src'
def strip(src):
    out=[];i=0;n=len(src);depth=0;errs=[]
    while i<n:
        c=src[i]
        if depth:
            if src.startswith('/*',i): depth+=1;i+=2;out.append('  ');continue
            if src.startswith('*/',i): depth-=1;i+=2;out.append('  ');continue
            out.append('\n' if c=='\n' else ' ');i+=1;continue
        if src.startswith('//',i):
            while i<n and src[i]!='\n': out.append(' ');i+=1
            continue
        if src.startswith('/*',i): depth=1;i+=2;out.append('  ');continue
        if src.startswith('"""',i):
            j=src.find('"""',i+3); j=n if j<0 else j+3
            out.append(re.sub(r'[^\n]',' ',src[i:j]));i=j;continue
        if c=='"':
            j=i+1
            while j<n and src[j]!='"' and src[j]!='\n':
                j+=2 if src[j]=='\\' else 1
            out.append(re.sub(r'[^\n]',' ',src[i:j+1]));i=j+1;continue
        if c=="'":
            m=re.match(r"'(\\.[^']*|[^'\\])'",src[i:])
            if m: out.append(' '*len(m.group(0)));i+=len(m.group(0));continue
        out.append(c);i+=1
    return ''.join(out),depth
SYM={ # symbol regex -> acceptable import suffixes/packages
 r'(?<![\w.])Icon\(':['androidx.compose.material3.Icon','androidx.compose.material3.*'],
 r'(?<![\w.])Text\(':['androidx.compose.material3.Text','androidx.compose.material3.*','androidx.compose.foundation.text.BasicText'],
 r'\.clip\(':['androidx.compose.ui.draw.clip','androidx.compose.ui.draw.*'],
 r'\.background\(':['androidx.compose.foundation.background','androidx.compose.foundation.*'],
 r'\.border\(':['androidx.compose.foundation.border','androidx.compose.foundation.*'],
 r'\.clickable\(':['androidx.compose.foundation.clickable','androidx.compose.foundation.*'],
 r'\.selectable\(':['androidx.compose.foundation.selection.selectable','androidx.compose.foundation.selection.*'],
 r'\.toggleable\(':['androidx.compose.foundation.selection.toggleable','androidx.compose.foundation.selection.*'],
 r'\.graphicsLayer\b':['androidx.compose.ui.graphics.graphicsLayer','androidx.compose.ui.graphics.*'],
 r'\.drawBehind\b':['androidx.compose.ui.draw.drawBehind','androidx.compose.ui.draw.*'],
 r'\.drawWithContent\b':['androidx.compose.ui.draw.drawWithContent','androidx.compose.ui.draw.*'],
 r'\.alpha\(':['androidx.compose.ui.draw.alpha','androidx.compose.ui.draw.*'],
 r'\.shadow\(':['androidx.compose.ui.draw.shadow','androidx.compose.ui.draw.*'],
 r'\.rotate\(':['androidx.compose.ui.draw.rotate','androidx.compose.ui.draw.*'],
 r'\.scale\(':['androidx.compose.ui.draw.scale','androidx.compose.ui.draw.*'],
 r'(?<![\w.])drawOutline\(':['androidx.compose.ui.graphics.drawOutline','androidx.compose.ui.graphics.*'],
 r'(?<![\w.])withTransform\b':['androidx.compose.ui.graphics.drawscope.withTransform','androidx.compose.ui.graphics.drawscope.*'],
 r'(?<![\w.])rotate\(\s*[\w.]+\s*,\s*[\w.]+\s*\)\s*\{':['androidx.compose.ui.graphics.drawscope.rotate','androidx.compose.ui.graphics.drawscope.*'],
 r'(?<![\w.])Stroke\(':['androidx.compose.ui.graphics.drawscope.Stroke','androidx.compose.ui.graphics.drawscope.*'],
 r'(?<![\w.])Brush\.':['androidx.compose.ui.graphics.Brush','androidx.compose.ui.graphics.*'],
 r'(?<![\w.])Color\.(Transparent|White|Black|Red|Unspecified)|(?<![\w.])Color\(':['androidx.compose.ui.graphics.Color','androidx.compose.ui.graphics.*'],
 r'(?<![\w.])CircleShape\b':['androidx.compose.foundation.shape.CircleShape','androidx.compose.foundation.shape.*'],
 r'(?<![\w.])RoundedCornerShape\(':['androidx.compose.foundation.shape.RoundedCornerShape','androidx.compose.foundation.shape.*'],
 r'(?<![\w.])Icons\.':['androidx.compose.material.icons.Icons'],
 r'(?<![\w.])stringResource\(':['androidx.compose.ui.res.stringResource'],
 r'(?<![\w.])pluralStringResource\(':['androidx.compose.ui.res.pluralStringResource'],
 r'(?<![\w.])painterResource\(':['androidx.compose.ui.res.painterResource'],
 r'(?<![\w.])LocalContext\b':['androidx.compose.ui.platform.LocalContext'],
 r'(?<![\w.])LocalLayoutDirection\b':['androidx.compose.ui.platform.LocalLayoutDirection'],
 r'(?<![\w.])LocalDensity\b':['androidx.compose.ui.platform.LocalDensity'],
 r'(?<![\w.])LocalClipboardManager\b':['androidx.compose.ui.platform.LocalClipboardManager'],
 r'(?<![\w.])LocalHapticFeedback\b':['androidx.compose.ui.platform.LocalHapticFeedback'],
 r'(?<![\w.])LocalFocusManager\b':['androidx.compose.ui.platform.LocalFocusManager'],
 r'(?<![\w.])LocalSoftwareKeyboardController\b':['androidx.compose.ui.platform.LocalSoftwareKeyboardController'],
 r'(?<![\w.])LocalLifecycleOwner\b':['androidx.lifecycle.compose.LocalLifecycleOwner','androidx.compose.ui.platform.LocalLifecycleOwner'],
 r'(?<![\w.])remember(Saveable)?\b':['androidx.compose.runtime.*','androidx.compose.runtime.remember','androidx.compose.runtime.saveable.rememberSaveable','androidx.compose.runtime.saveable.*'],
 r'(?<![\w.])mutableStateOf\(':['androidx.compose.runtime.*','androidx.compose.runtime.mutableStateOf'],
 r'(?<![\w.])mutableStateListOf\(':['androidx.compose.runtime.*','androidx.compose.runtime.mutableStateListOf'],
 r'(?<![\w.])LaunchedEffect\(':['androidx.compose.runtime.*','androidx.compose.runtime.LaunchedEffect'],
 r'(?<![\w.])DisposableEffect\(':['androidx.compose.runtime.*','androidx.compose.runtime.DisposableEffect'],
 r'(?<![\w.])rememberCoroutineScope\(':['androidx.compose.runtime.*','androidx.compose.runtime.rememberCoroutineScope'],
 r'(?<![\w.])derivedStateOf\b':['androidx.compose.runtime.*','androidx.compose.runtime.derivedStateOf'],
 r'(?<![\w.])CompositionLocalProvider\(':['androidx.compose.runtime.*','androidx.compose.runtime.CompositionLocalProvider'],
 r'(?<![\w.])rememberUpdatedState\(':['androidx.compose.runtime.*','androidx.compose.runtime.rememberUpdatedState'],
 r'(?<![\w.])collectAsStateWithLifecycle\(':['androidx.lifecycle.compose.collectAsStateWithLifecycle'],
 r'(?<![\w.])collectAsState\(':['androidx.compose.runtime.*','androidx.compose.runtime.collectAsState'],
 r'(?<![\w.])hiltViewModel\(':['androidx.hilt.navigation.compose.hiltViewModel'],
 r'(?<![\w.])viewModelScope\b':['androidx.lifecycle.viewModelScope'],
 r'(?<![\w.])FlowRow\(':['androidx.compose.foundation.layout.FlowRow','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])LazyColumn\(':['androidx.compose.foundation.lazy.LazyColumn','androidx.compose.foundation.lazy.*'],
 r'(?<![\w.])LazyRow\(':['androidx.compose.foundation.lazy.LazyRow','androidx.compose.foundation.lazy.*'],
 r'(?<![\w.])rememberLazyListState\(':['androidx.compose.foundation.lazy.rememberLazyListState','androidx.compose.foundation.lazy.*'],
 r'(?<![\w.])rememberScrollState\(':['androidx.compose.foundation.rememberScrollState','androidx.compose.foundation.*'],
 r'\.verticalScroll\(':['androidx.compose.foundation.verticalScroll','androidx.compose.foundation.*'],
 r'\.horizontalScroll\(':['androidx.compose.foundation.horizontalScroll','androidx.compose.foundation.*'],
 r'\.semantics\s*[{(]':['androidx.compose.ui.semantics.semantics','androidx.compose.ui.semantics.*'],
 r'(?<![\w.])contentDescription\s*=\s*[^,)]*\}?':[],
 r'\.testTag\(':['androidx.compose.ui.platform.testTag'],
 r'\.pointerInput\(':['androidx.compose.ui.input.pointer.pointerInput'],
 r'(?<![\w.])detectTapGestures\b':['androidx.compose.foundation.gestures.detectTapGestures','androidx.compose.foundation.gestures.*'],
 r'(?<![\w.])animate(Float|Dp|Color)AsState\(':['androidx.compose.animation.core.*','androidx.compose.animation.*','androidx.compose.animation.animateColorAsState'],
 r'(?<![\w.])rememberInfiniteTransition\(':['androidx.compose.animation.core.rememberInfiniteTransition','androidx.compose.animation.core.*'],
 r'(?<![\w.])tween\(':['androidx.compose.animation.core.tween','androidx.compose.animation.core.*'],
 r'(?<![\w.])spring\(':['androidx.compose.animation.core.spring','androidx.compose.animation.core.*'],
 r'(?<![\w.])Animatable\(':['androidx.compose.animation.core.Animatable','androidx.compose.animation.core.*'],
 r'(?<![\w.])AnimatedVisibility\(':['androidx.compose.animation.AnimatedVisibility','androidx.compose.animation.*'],
 r'(?<![\w.])fadeIn\(':['androidx.compose.animation.fadeIn','androidx.compose.animation.*'],
 r'(?<![\w.])fadeOut\(':['androidx.compose.animation.fadeOut','androidx.compose.animation.*'],
 r'(?<![\w.])Alignment[.,)\s]':['androidx.compose.ui.Alignment'],
 r'(?<![\w.])Arrangement\.':['androidx.compose.foundation.layout.Arrangement','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])PaddingValues\(':['androidx.compose.foundation.layout.PaddingValues','androidx.compose.foundation.layout.*'],
 r'\.padding\(':['androidx.compose.foundation.layout.padding','androidx.compose.foundation.layout.*'],
 r'\.fillMax(Width|Size|Height)\(':['androidx.compose.foundation.layout.fillMaxWidth','androidx.compose.foundation.layout.fillMaxSize','androidx.compose.foundation.layout.fillMaxHeight','androidx.compose.foundation.layout.*'],
 r'(?<=[\w)])\s*\.size\(\s*\d':['androidx.compose.foundation.layout.size','androidx.compose.foundation.layout.*'],
 r'\.height\(':['androidx.compose.foundation.layout.height','androidx.compose.foundation.layout.*'],
 r'\.width\(':['androidx.compose.foundation.layout.width','androidx.compose.foundation.layout.*'],
 r'\.weight\(':[],  # scope member
 r'\.offset\(':['androidx.compose.foundation.layout.offset','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])Spacer\(':['androidx.compose.foundation.layout.Spacer','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])Box\(':['androidx.compose.foundation.layout.Box','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])Column\(':['androidx.compose.foundation.layout.Column','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])Row\(':['androidx.compose.foundation.layout.Row','androidx.compose.foundation.layout.*'],
 r'(?<![\w.])MaterialTheme\.':['androidx.compose.material3.MaterialTheme','androidx.compose.material3.*'],
 r'(?<![\w.])CircularProgressIndicator\(':['androidx.compose.material3.CircularProgressIndicator','androidx.compose.material3.*'],
 r'(?<![\w.])LinearProgressIndicator\(':['androidx.compose.material3.LinearProgressIndicator','androidx.compose.material3.*'],
 r'(?<![\w.])Switch\(':['androidx.compose.material3.Switch','androidx.compose.material3.*'],
 r'(?<![\w.])Slider\(':['androidx.compose.material3.Slider','androidx.compose.material3.*'],
 r'(?<![\w.])HorizontalDivider\(':['androidx.compose.material3.HorizontalDivider','androidx.compose.material3.*'],
 r'(?<![\w.])HorizontalPager\(':['androidx.compose.foundation.pager.HorizontalPager','androidx.compose.foundation.pager.*'],
 r'(?<![\w.])rememberPagerState\(':['androidx.compose.foundation.pager.rememberPagerState','androidx.compose.foundation.pager.*'],
 r'(?<![\w.])ImageVector\b':['androidx.compose.ui.graphics.vector.ImageVector'],
 r'(?<![\w.])TextStyle\b':['androidx.compose.ui.text.TextStyle'],
 r'(?<![\w.])FontWeight\.':['androidx.compose.ui.text.font.FontWeight'],
 r'(?<![\w.])FontFamily\b':['androidx.compose.ui.text.font.FontFamily'],
 r'(?<![\w.])TextAlign\.':['androidx.compose.ui.text.style.TextAlign'],
 r'(?<![\w.])TextOverflow\.':['androidx.compose.ui.text.style.TextOverflow'],
 r'(?<![\w.])TextDirection\.':['androidx.compose.ui.text.style.TextDirection'],
 r'(?<![\w.])ContentScale\.':['androidx.compose.ui.layout.ContentScale'],
 r'(?<![\w.])Offset\(':['androidx.compose.ui.geometry.Offset'],
 r'(?<![\w.])Size\(':['androidx.compose.ui.geometry.Size'],
 r'(?<![\w.])Dp\b':['androidx.compose.ui.unit.Dp'],
 r'\d(\.\d+)?f?\.dp\b':['androidx.compose.ui.unit.dp','androidx.compose.ui.unit.*'],
 r'\d(\.\d+)?f?\.sp\b':['androidx.compose.ui.unit.sp','androidx.compose.ui.unit.*'],
 r'(?<![\w.])NavHost\(':['androidx.navigation.compose.NavHost','androidx.navigation.compose.*'],
 r'(?<![\w.])composable\(':['androidx.navigation.compose.composable','androidx.navigation.compose.*'],
 r'(?<![\w.])NavType\.':['androidx.navigation.NavType'],
 r'(?<![\w.])navArgument\(':['androidx.navigation.navArgument'],
 r'(?<![\w.])Dispatchers\.':['kotlinx.coroutines.Dispatchers','kotlinx.coroutines.*'],
 r'(?<![\w.])withContext\(':['kotlinx.coroutines.withContext','kotlinx.coroutines.*'],
 r'(?<![\w.])launch\s*[{(]':[],
 r'(?<![\w.])stateIn\(':['kotlinx.coroutines.flow.stateIn','kotlinx.coroutines.flow.*'],
 r'(?<![\w.])SharingStarted\.':['kotlinx.coroutines.flow.SharingStarted','kotlinx.coroutines.flow.*'],
 r'(?<![\w.])Log\.':['android.util.Log'],
 r'(?<![\w.])Uri\b':['android.net.Uri'],
 r'(?<![\w.])Intent\(':['android.content.Intent'],
 r'(?<![\w.])Bitmap\b':['android.graphics.Bitmap'],
 r'(?<![\w.])Inject\b':['javax.inject.Inject'],
}
COMPOSABLE_CALLS=re.compile(r'(?<![\w.])(MaterialTheme\.(typography|colorScheme|shapes)|stringResource\(|Aura\.\w+|LocalContext\.current|LocalReduceMotion\.current|remember\w*\(|collectAsStateWithLifecycle\()')
def main():
    bad=0
    files=glob.glob(root+'/**/*.kt',recursive=True)
    for f in sorted(files):
        raw=open(f,encoding='utf-8').read()
        s,depth=strip(raw)
        rel=os.path.relpath(f)
        if depth: print(f'{rel}: UNCLOSED BLOCK COMMENT (depth {depth})');bad+=1
        imps=set(m.group(1) for m in re.finditer(r'^import\s+([\w.*]+)',s,re.M))
        pkg=(re.search(r'^package\s+([\w.]+)',s,re.M) or [0,''])[1]
        body=re.sub(r'^(import|package)\s.*$','',s,flags=re.M)
        wild={i[:-2] for i in imps if i.endswith('.*')}
        for pat,ok in SYM.items():
            if not ok: continue
            if re.search(pat,body):
                if not any(o in imps for o in ok) and not any(o.rsplit('.',1)[0] in wild for o in ok):
                    # same-package or locally defined?
                    name=ok[0].rsplit('.',1)[1]
                    if re.search(r'\b(fun|class|object|val)\s+'+re.escape(name)+r'\b',body): continue
                    print(f'{rel}: uses /{pat}/ without import (need one of {ok[:2]})');bad+=1
        for m in imps:
            if m.endswith(('.slideIntoContainer','.slideOutOfContainer','.weight','.align','.matchParentSize')) :
                print(f'{rel}: invalid member import {m}');bad+=1
        if 'LiveRegionMode.Off' in s: print(f'{rel}: LiveRegionMode.Off');bad+=1
        # composable-context: non-@Composable fun bodies with composable calls
        lines=s.split('\n')
        for idx,l in enumerate(lines):
            m=re.match(r'(\s*)(?:(?:private|internal|public|inline)\s+)*fun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(',l)
            if not m: continue
            prev=' '.join(lines[max(0,idx-2):idx])+l
            if '@Composable' in prev.split('fun ')[0] if 'fun ' in prev else False: continue
            if re.search(r'@Composable\s*$',lines[idx-1] if idx else '') or re.search(r'@Composable',l.split('fun')[0]) : continue
            # body extent
            ind=len(m.group(1)); j=idx; depthb=0; started=False; body_lines=[]
            while j<len(lines):
                t=lines[j]; body_lines.append(t)
                depthb+=t.count('{')-t.count('}')
                if '{' in t: started=True
                if started and depthb<=0: break
                if not started and j>idx and not t.rstrip().endswith(('=',',','(')) and '=' not in l and False: break
                if not started and '=' in l and j>idx+3: break
                j+=1
            txt='\n'.join(body_lines)
            # strip nested composable lambdas is hard; flag only getter-style direct uses
            if re.search(r'(?<![\w.])(MaterialTheme\.(typography|colorScheme)|stringResource\(|Aura\.(text|bg|accent|glass|danger|ok|warn|border|surface)\w*)',txt):
                print(f'{rel}:{idx+1}: non-@Composable fun {m.group(2)} uses composable getters (verify)');bad+=1
    print('findings:',bad)
main()
